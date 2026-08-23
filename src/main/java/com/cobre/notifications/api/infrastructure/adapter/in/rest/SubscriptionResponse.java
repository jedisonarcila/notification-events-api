package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.core.domain.Subscription;

/** Response DTO for a subscription, matching contracts/openapi.yaml's Subscription schema. */
public record SubscriptionResponse(String subscriptionId, String eventType, String webhookUrl, boolean active) {

    public static SubscriptionResponse from(Subscription subscription) {
        return new SubscriptionResponse(
            subscription.subscriptionId(),
            subscription.eventType(),
            subscription.webhookUrl().value(),
            subscription.active());
    }
}
