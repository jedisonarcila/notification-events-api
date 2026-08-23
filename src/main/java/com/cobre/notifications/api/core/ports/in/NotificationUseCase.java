package com.cobre.notifications.api.core.ports.in;

import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.NotificationFilter;
import com.cobre.notifications.api.core.domain.Page;

/** Everything the API exposes for the notifications flow (US-1..US-3, FR-001..FR-013). */
public interface NotificationUseCase {

    Page<NotificationEvent> list(String clientId, NotificationFilter filter, String cursor);

    NotificationEvent get(String clientId, String notificationEventId);

    /** Returns the notification that was replayed (e.g. so callers can tag metrics/logs by its event_type). */
    NotificationEvent replay(String clientId, String notificationEventId);
}
