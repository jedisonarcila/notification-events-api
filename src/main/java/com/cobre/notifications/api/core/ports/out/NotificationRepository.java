package com.cobre.notifications.api.core.ports.out;

import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.NotificationFilter;
import com.cobre.notifications.api.core.domain.Page;

import java.util.Optional;

/**
 * Output port for reading notification outcomes. Every method takes {@code clientId} so
 * isolation (A01) is a compile-time requirement, never an optional check.
 */
public interface NotificationRepository {

    Page<NotificationEvent> query(String clientId, NotificationFilter filter, String cursor);

    /**
     * Resolves by the notification's deterministic id, returning empty if it does not exist OR if
     * it belongs to a different client (the ownership check is enforced by the implementation,
     * not left to callers).
     */
    Optional<NotificationEvent> findById(String clientId, String notificationEventId);
}
