package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.application.config.MetricsConfig;
import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.ports.in.SubscriptionUseCase;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** HTTP entry adapter for the subscriptions resource family (US-4..US-6, FR-014..FR-025). */
@RestController
public class SubscriptionController {

    private final SubscriptionUseCase subscriptionUseCase;
    private final ClientIdResolver clientIdResolver;
    private final MeterRegistry meterRegistry;

    public SubscriptionController(
        SubscriptionUseCase subscriptionUseCase,
        ClientIdResolver clientIdResolver,
        MeterRegistry meterRegistry) {
        this.subscriptionUseCase = subscriptionUseCase;
        this.clientIdResolver = clientIdResolver;
        this.meterRegistry = meterRegistry;
    }

    @PostMapping("/subscriptions")
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriptionResponse create(@AuthenticationPrincipal Jwt jwt, @RequestBody CreateSubscriptionRequest request) {
        String clientId = clientIdResolver.resolve(jwt);
        Subscription subscription = subscriptionUseCase.create(clientId, request.eventType(), request.webhookUrl());
        meterRegistry.counter(MetricsConfig.SUBSCRIPTIONS_CREATED,
            MetricsConfig.TAG_CLIENT_ID, clientId,
            MetricsConfig.TAG_EVENT_TYPE, subscription.eventType()).increment();
        return SubscriptionResponse.from(subscription);
    }

    @GetMapping("/subscriptions")
    public List<SubscriptionResponse> list(@AuthenticationPrincipal Jwt jwt) {
        String clientId = clientIdResolver.resolve(jwt);
        return subscriptionUseCase.list(clientId).stream().map(SubscriptionResponse::from).toList();
    }

    @GetMapping("/subscriptions/{subscriptionId}")
    public SubscriptionResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String subscriptionId) {
        String clientId = clientIdResolver.resolve(jwt);
        return SubscriptionResponse.from(subscriptionUseCase.get(clientId, subscriptionId));
    }

    @PutMapping("/subscriptions/{subscriptionId}")
    public SubscriptionResponse update(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable String subscriptionId,
        @RequestBody UpdateSubscriptionRequest request) {
        String clientId = clientIdResolver.resolve(jwt);
        return SubscriptionResponse.from(
            subscriptionUseCase.update(clientId, subscriptionId, request.webhookUrl()));
    }

    @DeleteMapping("/subscriptions/{subscriptionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable String subscriptionId) {
        String clientId = clientIdResolver.resolve(jwt);
        subscriptionUseCase.deactivate(clientId, subscriptionId);
    }
}
