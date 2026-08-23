package com.cobre.notifications.api.core.domain;

import java.time.Instant;

/**
 * One delivery attempt's terminal outcome for a client's subscribed event. Always owned by
 * exactly one {@code clientId}; this API never mutates the delivery outcome itself, it only reads
 * it (and, on replay, re-publishes a task referencing it).
 */
public record NotificationEvent(
    String clientId,
    String notificationEventId,
    String eventType,
    DeliveryStatus deliveryStatus,
    Instant deliveryDate,
    int attemptCount,
    String lastError,
    WebhookUrl webhookUrl
) {
}
