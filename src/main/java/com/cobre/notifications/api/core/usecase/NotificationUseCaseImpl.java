package com.cobre.notifications.api.core.usecase;

import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.DeliveryTask;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.NotificationFilter;
import com.cobre.notifications.api.core.domain.Page;
import com.cobre.notifications.api.core.domain.exception.ConflictException;
import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import com.cobre.notifications.api.core.ports.in.NotificationUseCase;
import com.cobre.notifications.api.core.ports.out.DeliveryTaskPublisher;
import com.cobre.notifications.api.core.ports.out.NotificationRepository;

/**
 * All notification-flow use cases: list, detail, and replay (US-1..US-3). Replay is a single
 * publish-and-return operation: no blocking wait, no retry loop, no delivery logic lives here
 * (constitution boundary — that stays exclusively in notification-events-delivery). Idempotency
 * is preserved by reusing the existing notification's deterministic id, never minting a new one.
 */
public class NotificationUseCaseImpl implements NotificationUseCase {

    private final NotificationRepository repository;
    private final DeliveryTaskPublisher publisher;

    public NotificationUseCaseImpl(NotificationRepository repository, DeliveryTaskPublisher publisher) {
        this.repository = repository;
        this.publisher = publisher;
    }

    @Override
    public Page<NotificationEvent> list(String clientId, NotificationFilter filter, String cursor) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new InvalidRequestException("'from' must not be after 'to'");
        }
        return repository.query(clientId, filter, cursor);
    }

    @Override
    public NotificationEvent get(String clientId, String notificationEventId) {
        return repository.findById(clientId, notificationEventId)
            .orElseThrow(() -> new NotFoundException("Notification not found"));
    }

    @Override
    public NotificationEvent replay(String clientId, String notificationEventId) {
        NotificationEvent notification = repository.findById(clientId, notificationEventId)
            .orElseThrow(() -> new NotFoundException("Notification not found"));

        if (notification.deliveryStatus() != DeliveryStatus.FAILED) {
            throw new ConflictException("Only a FAILED notification can be replayed");
        }

        publisher.publish(new DeliveryTask(
            notification.clientId(),
            notification.notificationEventId(),
            notification.eventType(),
            notification.webhookUrl()));

        return notification;
    }
}
