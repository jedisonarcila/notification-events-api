package com.cobre.notifications.api.infrastructure.adapter.out.dynamo;

import com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity.NotificationEventItem;

import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.NotificationFilter;
import com.cobre.notifications.api.core.domain.Page;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.ports.out.NotificationRepository;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbIndex;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the {@code notification_events} table (owned/written by notification-events-delivery;
 * this repository never writes to it — replay only publishes a task, see
 * {@link com.cobre.notifications.api.infrastructure.adapter.out.sqs.SqsDeliveryTaskPublisher}). Never issues a
 * {@code Scan}: every query is bound to the caller's {@code client_id} partition, either directly
 * (base table) or via the {@code gsi-status} index.
 */
@Repository
public class DynamoNotificationRepository implements NotificationRepository {

    private final DynamoDbTable<NotificationEventItem> table;
    private final DynamoDbIndex<NotificationEventItem> statusIndex;

    public DynamoNotificationRepository(DynamoDbTable<NotificationEventItem> notificationEventTable) {
        this.table = notificationEventTable;
        this.statusIndex = notificationEventTable.index("gsi-status");
    }

    @Override
    public Page<NotificationEvent> query(String clientId, NotificationFilter filter, String cursor) {
        Map<String, AttributeValue> exclusiveStartKey = cursor != null ? PaginationCursor.decode(cursor) : null;

        QueryEnhancedRequest.Builder requestBuilder = QueryEnhancedRequest.builder()
            .limit(filter.limit())
            .scanIndexForward(false);
        if (exclusiveStartKey != null) {
            requestBuilder.exclusiveStartKey(exclusiveStartKey);
        }

        software.amazon.awssdk.enhanced.dynamodb.model.Page<NotificationEventItem> firstPage;
        if (filter.status() != null) {
            String partitionValue = NotificationEventItem.buildClientIdStatus(clientId, filter.status().name());
            QueryConditional condition = dateRangeCondition(partitionValue, filter.from(), filter.to(), false);
            firstPage = statusIndex.query(requestBuilder.queryConditional(condition).build())
                .iterator().next();
        } else {
            QueryConditional condition = dateRangeCondition(clientId, filter.from(), filter.to(), true);
            firstPage = table.query(requestBuilder.queryConditional(condition).build())
                .iterator().next();
        }

        List<NotificationEvent> items = firstPage.items().stream().map(this::toDomain).toList();
        String nextCursor = (firstPage.lastEvaluatedKey() != null && !firstPage.lastEvaluatedKey().isEmpty())
            ? PaginationCursor.encode(firstPage.lastEvaluatedKey())
            : null;
        return Page.of(items, nextCursor);
    }

    /**
     * Builds the sort-key range condition. {@code compositeSortKey} is true for the base table
     * (sk = "delivery_date#notification_event_id") and false for the gsi-status index
     * (sort key = delivery_date alone).
     */
    private QueryConditional dateRangeCondition(String partitionValue, Instant from, Instant to, boolean compositeSortKey) {
        String lowSuffix = compositeSortKey ? "#" : "";
        String highSuffix = compositeSortKey ? "#￿" : "";

        if (from != null && to != null) {
            return QueryConditional.sortBetween(
                Key.builder().partitionValue(partitionValue).sortValue(from.toString() + lowSuffix).build(),
                Key.builder().partitionValue(partitionValue).sortValue(to.toString() + highSuffix).build());
        }
        if (from != null) {
            return QueryConditional.sortGreaterThanOrEqualTo(
                Key.builder().partitionValue(partitionValue).sortValue(from.toString() + lowSuffix).build());
        }
        if (to != null) {
            return QueryConditional.sortLessThanOrEqualTo(
                Key.builder().partitionValue(partitionValue).sortValue(to.toString() + highSuffix).build());
        }
        return QueryConditional.keyEqualTo(Key.builder().partitionValue(partitionValue).build());
    }

    @Override
    public Optional<NotificationEvent> findById(String clientId, String notificationEventId) {
        QueryConditional condition = QueryConditional.keyEqualTo(Key.builder().partitionValue(clientId).build());
        QueryEnhancedRequest request = QueryEnhancedRequest.builder()
            .queryConditional(condition)
            .filterExpression(software.amazon.awssdk.enhanced.dynamodb.Expression.builder()
                .expression("notification_event_id = :id")
                .putExpressionValue(":id", AttributeValue.builder().s(notificationEventId).build())
                .build())
            .build();

        return table.query(request).items().stream()
            .findFirst()
            .map(this::toDomain);
    }

    private NotificationEvent toDomain(NotificationEventItem item) {
        return new NotificationEvent(
            item.getClientId(),
            item.getNotificationEventId(),
            item.getEventType(),
            DeliveryStatus.valueOf(item.getDeliveryStatus()),
            Instant.parse(item.getDeliveryDate()),
            item.getAttemptCount() != null ? item.getAttemptCount() : 0,
            item.getLastError(),
            WebhookUrl.of(item.getWebhookUrl()));
    }
}
