package com.cobre.notifications.api.core.usecase;

import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.ConflictException;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import com.cobre.notifications.api.core.ports.in.SubscriptionUseCase;
import com.cobre.notifications.api.core.ports.out.SubscriptionRepository;

import java.util.List;
import java.util.UUID;

/** All subscription-flow use cases: create, list, get, update, deactivate (US-4..US-6). */
public class SubscriptionUseCaseImpl implements SubscriptionUseCase {

    private final SubscriptionRepository repository;

    public SubscriptionUseCaseImpl(SubscriptionRepository repository) {
        this.repository = repository;
    }

    @Override
    public Subscription create(String clientId, String eventType, String rawWebhookUrl) {
        WebhookUrl webhookUrl = WebhookUrl.of(rawWebhookUrl);

        if (repository.existsActiveByEventTypeAndWebhookUrl(clientId, eventType, webhookUrl.value())) {
            throw new ConflictException(
                "An active subscription with this event_type and webhook_url already exists");
        }

        Subscription subscription = new Subscription(
            clientId, UUID.randomUUID().toString(), eventType, webhookUrl, true);
        return repository.create(subscription);
    }

    @Override
    public List<Subscription> list(String clientId) {
        return repository.listByClient(clientId);
    }

    @Override
    public Subscription get(String clientId, String subscriptionId) {
        return repository.findById(clientId, subscriptionId)
            .orElseThrow(() -> new NotFoundException("Subscription not found"));
    }

    @Override
    public Subscription update(String clientId, String subscriptionId, String rawWebhookUrl) {
        Subscription subscription = repository.findById(clientId, subscriptionId)
            .orElseThrow(() -> new NotFoundException("Subscription not found"));

        WebhookUrl newWebhookUrl = WebhookUrl.of(rawWebhookUrl);
        return repository.update(subscription.withWebhookUrl(newWebhookUrl));
    }

    @Override
    public void deactivate(String clientId, String subscriptionId) {
        Subscription subscription = repository.findById(clientId, subscriptionId)
            .orElseThrow(() -> new NotFoundException("Subscription not found"));

        repository.update(subscription.deactivated());
    }
}
