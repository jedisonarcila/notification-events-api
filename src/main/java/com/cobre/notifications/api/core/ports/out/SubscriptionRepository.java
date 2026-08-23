package com.cobre.notifications.api.core.ports.out;

import com.cobre.notifications.api.core.domain.Subscription;

import java.util.List;
import java.util.Optional;

/**
 * Output port for subscription persistence. Every method takes {@code clientId} so isolation
 * (A01) is a compile-time requirement, never an optional check.
 */
public interface SubscriptionRepository {

    Subscription create(Subscription subscription);

    boolean existsActiveByEventTypeAndWebhookUrl(String clientId, String eventType, String webhookUrl);

    List<Subscription> listByClient(String clientId);

    Optional<Subscription> findById(String clientId, String subscriptionId);

    Subscription update(Subscription subscription);
}
