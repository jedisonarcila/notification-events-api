package com.cobre.notifications.api.core.domain;

/**
 * A client's configured link between an event type and a destination webhook. Always owned by
 * exactly one {@code clientId}. Immutable — an update or deactivation produces a new instance
 * (the adapter layer persists the new state).
 */
public record Subscription(
    String clientId,
    String subscriptionId,
    String eventType,
    WebhookUrl webhookUrl,
    boolean active
) {

    public Subscription withWebhookUrl(WebhookUrl newWebhookUrl) {
        return new Subscription(clientId, subscriptionId, eventType, newWebhookUrl, active);
    }

    public Subscription deactivated() {
        return new Subscription(clientId, subscriptionId, eventType, webhookUrl, false);
    }
}
