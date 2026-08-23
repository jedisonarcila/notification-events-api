package com.cobre.notifications.api.infrastructure.adapter.out.sqs;

/** Wire shape of a replay task published to the {@code deliveries} queue. */
public record DeliveryTaskMessage(
    String clientId,
    String notificationEventId,
    String eventType,
    String webhookUrl
) {
}
