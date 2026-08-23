package com.cobre.notifications.api.core.ports.in;

import com.cobre.notifications.api.core.domain.Subscription;

import java.util.List;

/** Everything the API exposes for the subscriptions flow (US-4..US-6, FR-014..FR-025). */
public interface SubscriptionUseCase {

    Subscription create(String clientId, String eventType, String webhookUrl);

    List<Subscription> list(String clientId);

    Subscription get(String clientId, String subscriptionId);

    Subscription update(String clientId, String subscriptionId, String webhookUrl);

    void deactivate(String clientId, String subscriptionId);
}
