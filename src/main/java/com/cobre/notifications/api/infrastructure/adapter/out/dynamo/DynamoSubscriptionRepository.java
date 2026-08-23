package com.cobre.notifications.api.infrastructure.adapter.out.dynamo;

import com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity.SubscriptionItem;

import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.ports.out.SubscriptionRepository;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.util.List;
import java.util.Optional;

/**
 * Owns the {@code subscriptions} table (CRUD, unlike {@code notification_events} which this API
 * only reads). Every operation is scoped to the caller's {@code client_id} partition; a lookup
 * for a subscription id not owned by the caller returns empty, never another tenant's row.
 */
@Repository
public class DynamoSubscriptionRepository implements SubscriptionRepository {

    private final DynamoDbTable<SubscriptionItem> table;

    public DynamoSubscriptionRepository(DynamoDbTable<SubscriptionItem> subscriptionTable) {
        this.table = subscriptionTable;
    }

    @Override
    public Subscription create(Subscription subscription) {
        table.putItem(toItem(subscription));
        return subscription;
    }

    @Override
    public boolean existsActiveByEventTypeAndWebhookUrl(String clientId, String eventType, String webhookUrl) {
        QueryConditional condition = QueryConditional.sortBeginsWith(
            Key.builder().partitionValue(clientId).sortValue(eventType + "#").build());
        QueryEnhancedRequest request = QueryEnhancedRequest.builder()
            .queryConditional(condition)
            .filterExpression(Expression.builder()
                .expression("active = :active AND webhook_url = :url")
                .putExpressionValue(":active", AttributeValue.builder().bool(true).build())
                .putExpressionValue(":url", AttributeValue.builder().s(webhookUrl).build())
                .build())
            .build();

        return table.query(request).items().stream().findAny().isPresent();
    }

    @Override
    public List<Subscription> listByClient(String clientId) {
        QueryConditional condition = QueryConditional.keyEqualTo(Key.builder().partitionValue(clientId).build());
        return table.query(QueryEnhancedRequest.builder().queryConditional(condition).build())
            .items().stream()
            .map(this::toDomain)
            .toList();
    }

    @Override
    public Optional<Subscription> findById(String clientId, String subscriptionId) {
        QueryConditional condition = QueryConditional.keyEqualTo(Key.builder().partitionValue(clientId).build());
        QueryEnhancedRequest request = QueryEnhancedRequest.builder()
            .queryConditional(condition)
            .filterExpression(Expression.builder()
                .expression("subscription_id = :id")
                .putExpressionValue(":id", AttributeValue.builder().s(subscriptionId).build())
                .build())
            .build();

        return table.query(request).items().stream()
            .findFirst()
            .map(this::toDomain);
    }

    @Override
    public Subscription update(Subscription subscription) {
        table.putItem(toItem(subscription));
        return subscription;
    }

    private SubscriptionItem toItem(Subscription subscription) {
        SubscriptionItem item = new SubscriptionItem();
        item.setClientId(subscription.clientId());
        item.setSk(SubscriptionItem.buildSk(subscription.eventType(), subscription.subscriptionId()));
        item.setSubscriptionId(subscription.subscriptionId());
        item.setEventType(subscription.eventType());
        item.setWebhookUrl(subscription.webhookUrl().value());
        item.setActive(subscription.active());
        return item;
    }

    private Subscription toDomain(SubscriptionItem item) {
        return new Subscription(
            item.getClientId(),
            item.getSubscriptionId(),
            item.getEventType(),
            WebhookUrl.of(item.getWebhookUrl()),
            Boolean.TRUE.equals(item.getActive()));
    }
}
