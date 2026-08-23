package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.core.domain.NotificationEvent;

/** Response DTO for a single notification, matching contracts/openapi.yaml's NotificationEvent schema. */
public record NotificationResponse(
    String notificationEventId,
    String eventType,
    String deliveryStatus,
    String deliveryDate,
    int attemptCount,
    String lastError,
    String webhookUrl
) {

    public static NotificationResponse from(NotificationEvent event) {
        return new NotificationResponse(
            event.notificationEventId(),
            event.eventType(),
            event.deliveryStatus().name(),
            event.deliveryDate().toString(),
            event.attemptCount(),
            event.lastError(),
            event.webhookUrl().value());
    }
}
