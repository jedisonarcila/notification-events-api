package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.application.config.AppAwsProperties;
import com.cobre.notifications.api.application.config.MetricsConfig;
import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.NotificationFilter;
import com.cobre.notifications.api.core.ports.in.NotificationUseCase;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** HTTP entry adapter for the notifications resource family (US-1..US-3, FR-001..FR-013). */
@RestController
public class NotificationController {

    private static final Logger log = LoggerFactory.getLogger(NotificationController.class);

    private final NotificationUseCase notificationUseCase;
    private final ClientIdResolver clientIdResolver;
    private final AppAwsProperties properties;
    private final MeterRegistry meterRegistry;

    public NotificationController(
        NotificationUseCase notificationUseCase,
        ClientIdResolver clientIdResolver,
        AppAwsProperties properties,
        MeterRegistry meterRegistry) {
        this.notificationUseCase = notificationUseCase;
        this.clientIdResolver = clientIdResolver;
        this.properties = properties;
        this.meterRegistry = meterRegistry;
    }

    @GetMapping("/notification_events")
    public NotificationPageResponse list(
        @AuthenticationPrincipal Jwt jwt,
        @RequestParam(required = false) Instant from,
        @RequestParam(required = false) Instant to,
        @RequestParam(required = false) DeliveryStatus status,
        @RequestParam(required = false) String cursor,
        @RequestParam(required = false) Integer limit) {
        String clientId = clientIdResolver.resolve(jwt);
        int resolvedLimit = resolveLimit(limit);
        NotificationFilter filter = new NotificationFilter(from, to, status, resolvedLimit);
        return NotificationPageResponse.from(notificationUseCase.list(clientId, filter, cursor));
    }

    @GetMapping("/notification_events/{id}")
    public NotificationResponse detail(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        String clientId = clientIdResolver.resolve(jwt);
        NotificationEvent notification = notificationUseCase.get(clientId, id);
        meterRegistry.counter(MetricsConfig.NOTIFICATIONS_VIEWED,
            MetricsConfig.TAG_CLIENT_ID, clientId,
            MetricsConfig.TAG_EVENT_TYPE, notification.eventType()).increment();
        return NotificationResponse.from(notification);
    }

    @PostMapping("/notification_events/{id}/replay")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ReplayAcceptedResponse replay(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        String clientId = clientIdResolver.resolve(jwt);
        NotificationEvent replayed = notificationUseCase.replay(clientId, id);
        meterRegistry.counter(MetricsConfig.NOTIFICATIONS_REPLAY_ACCEPTED,
            MetricsConfig.TAG_CLIENT_ID, clientId,
            MetricsConfig.TAG_EVENT_TYPE, replayed.eventType()).increment();
        log.info("Replay accepted for client_id={} event_type={}", clientId, replayed.eventType());
        return ReplayAcceptedResponse.of(id);
    }

    private int resolveLimit(Integer requested) {
        if (requested == null) {
            return properties.getPagination().getDefaultLimit();
        }
        return Math.min(requested, properties.getPagination().getMaxLimit());
    }
}
