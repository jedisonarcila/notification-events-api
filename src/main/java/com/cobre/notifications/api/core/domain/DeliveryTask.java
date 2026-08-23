package com.cobre.notifications.api.core.domain;

/**
 * A delivery attempt to be re-injected into the {@code deliveries} queue on replay. Reuses the
 * original notification's deterministic id and webhook URL so the delivery worker's idempotency
 * guarantee (notification_event_id) is preserved.
 */
public record DeliveryTask(
    String clientId,
    String notificationEventId,
    String eventType,
    WebhookUrl webhookUrl
) {
}
