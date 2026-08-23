package com.cobre.notifications.api.infrastructure.adapter.out.dynamo;

import com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity.NotificationEventItem;

import com.cobre.notifications.api.infrastructure.adapter.out.LocalStackTestBase;
import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.NotificationFilter;
import com.cobre.notifications.api.core.domain.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class DynamoNotificationRepositoryQueryIT extends LocalStackTestBase {

    @Autowired
    private DynamoDbTable<NotificationEventItem> table;

    private DynamoNotificationRepository repository;

    private static final String CLIENT_A = "client-query-a";
    private static final String CLIENT_B = "client-query-b";

    @BeforeEach
    void setUp() {
        repository = new DynamoNotificationRepository(table);
        seed(CLIENT_A, "evt-completed-1", "payment.completed", DeliveryStatus.COMPLETED, "2026-08-01T00:00:00Z");
        seed(CLIENT_A, "evt-failed-1", "payment.completed", DeliveryStatus.FAILED, "2026-08-02T00:00:00Z");
        seed(CLIENT_A, "evt-failed-2", "payment.completed", DeliveryStatus.FAILED, "2026-08-03T00:00:00Z");
        seed(CLIENT_B, "evt-other-client", "payment.completed", DeliveryStatus.FAILED, "2026-08-02T00:00:00Z");
    }

    private void seed(String clientId, String notificationEventId, String eventType,
                       DeliveryStatus status, String deliveryDateIso) {
        NotificationEventItem item = new NotificationEventItem();
        item.setClientId(clientId);
        item.setSk(NotificationEventItem.buildSk(deliveryDateIso, notificationEventId));
        item.setClientIdStatus(NotificationEventItem.buildClientIdStatus(clientId, status.name()));
        item.setNotificationEventId(notificationEventId);
        item.setEventType(eventType);
        item.setDeliveryStatus(status.name());
        item.setDeliveryDate(deliveryDateIso);
        item.setAttemptCount(1);
        item.setWebhookUrl("https://example.com/hooks");
        table.putItem(item);
    }

    @Test
    void listsOnlyTheRequestingClientsNotificationsWhenNoStatusFilterIsGiven() {
        Page<NotificationEvent> page = repository.query(
            CLIENT_A, new NotificationFilter(null, null, null, 50), null);

        assertThat(page.items()).hasSize(3);
        assertThat(page.items()).allMatch(n -> n.clientId().equals(CLIENT_A));
    }

    @Test
    void mostRecentNotificationComesFirst() {
        Page<NotificationEvent> page = repository.query(
            CLIENT_A, new NotificationFilter(null, null, null, 50), null);

        assertThat(page.items().get(0).notificationEventId()).isEqualTo("evt-failed-2");
        assertThat(page.items().get(2).notificationEventId()).isEqualTo("evt-completed-1");
    }

    @Test
    void filtersByStatusUsingTheGsiWithoutReturningOtherStatuses() {
        Page<NotificationEvent> page = repository.query(
            CLIENT_A, new NotificationFilter(null, null, DeliveryStatus.FAILED, 50), null);

        assertThat(page.items()).hasSize(2);
        assertThat(page.items()).allMatch(n -> n.deliveryStatus() == DeliveryStatus.FAILED);
    }

    @Test
    void filtersByDateRange() {
        Page<NotificationEvent> page = repository.query(
            CLIENT_A,
            new NotificationFilter(Instant.parse("2026-08-02T00:00:00Z"), Instant.parse("2026-08-02T23:59:59Z"), null, 50),
            null);

        assertThat(page.items()).extracting(NotificationEvent::notificationEventId)
            .containsExactly("evt-failed-1");
    }

    @Test
    void paginatesWithoutRepeatingOrOmittingItems() {
        NotificationFilter filter = new NotificationFilter(null, null, null, 1);

        Page<NotificationEvent> firstPage = repository.query(CLIENT_A, filter, null);
        assertThat(firstPage.items()).hasSize(1);
        assertThat(firstPage.nextCursor()).isNotNull();

        Page<NotificationEvent> secondPage = repository.query(CLIENT_A, filter, firstPage.nextCursor());
        assertThat(secondPage.items()).hasSize(1);

        Page<NotificationEvent> thirdPage = repository.query(CLIENT_A, filter, secondPage.nextCursor());
        assertThat(thirdPage.items()).hasSize(1);
        assertThat(thirdPage.nextCursor()).isNull();

        Set<String> allIds = new HashSet<>();
        for (NotificationEvent event : List.of(firstPage.items().get(0), secondPage.items().get(0), thirdPage.items().get(0))) {
            assertThat(allIds.add(event.notificationEventId())).as("no duplicate across pages").isTrue();
        }
        assertThat(allIds).containsExactlyInAnyOrder("evt-completed-1", "evt-failed-1", "evt-failed-2");
    }

    @Test
    void returnsAnEmptyPageWhenNothingMatches() {
        Page<NotificationEvent> page = repository.query(
            "client-with-no-notifications", new NotificationFilter(null, null, null, 50), null);

        assertThat(page.items()).isEmpty();
        assertThat(page.nextCursor()).isNull();
    }
}
