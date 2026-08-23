package com.cobre.notifications.api.infrastructure.adapter.out.dynamo;

import com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity.NotificationEventItem;

import com.cobre.notifications.api.infrastructure.adapter.out.LocalStackTestBase;
import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Confirms the cross-tenant ownership guarantee described in research.md #4: because findById
 * queries are scoped to the caller's client_id partition, an item belonging to a different client
 * can never be returned, even when it shares the same notification_event_id filter value.
 */
@SpringBootTest
@ActiveProfiles("test")
class DynamoNotificationRepositoryFindByIdIT extends LocalStackTestBase {

    @Autowired
    private DynamoDbTable<NotificationEventItem> table;

    private DynamoNotificationRepository repository;

    private static final String CLIENT_A = "client-findbyid-a";
    private static final String CLIENT_B = "client-findbyid-b";

    @BeforeEach
    void setUp() {
        repository = new DynamoNotificationRepository(table);
        seed(CLIENT_A, "evt-owned-by-a", DeliveryStatus.FAILED, "2026-08-01T00:00:00Z");
        seed(CLIENT_B, "evt-owned-by-b", DeliveryStatus.FAILED, "2026-08-01T00:00:00Z");
    }

    private void seed(String clientId, String notificationEventId, DeliveryStatus status, String deliveryDateIso) {
        NotificationEventItem item = new NotificationEventItem();
        item.setClientId(clientId);
        item.setSk(NotificationEventItem.buildSk(deliveryDateIso, notificationEventId));
        item.setClientIdStatus(NotificationEventItem.buildClientIdStatus(clientId, status.name()));
        item.setNotificationEventId(notificationEventId);
        item.setEventType("payment.completed");
        item.setDeliveryStatus(status.name());
        item.setDeliveryDate(deliveryDateIso);
        item.setAttemptCount(1);
        item.setWebhookUrl("https://example.com/hooks");
        table.putItem(item);
    }

    @Test
    void returnsTheNotificationWhenOwnedByTheRequestingClient() {
        Optional<NotificationEvent> result = repository.findById(CLIENT_A, "evt-owned-by-a");

        assertThat(result).isPresent();
        assertThat(result.get().clientId()).isEqualTo(CLIENT_A);
    }

    @Test
    void returnsEmptyWhenTheItemBelongsToADifferentClient() {
        Optional<NotificationEvent> result = repository.findById(CLIENT_A, "evt-owned-by-b");

        assertThat(result).isEmpty();
    }

    @Test
    void returnsEmptyWhenTheIdDoesNotExistAtAll() {
        Optional<NotificationEvent> result = repository.findById(CLIENT_A, "does-not-exist");

        assertThat(result).isEmpty();
    }
}
