package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.Page;

import java.util.List;

/** Response DTO for a page of notifications, matching contracts/openapi.yaml's NotificationEventPage schema. */
public record NotificationPageResponse(List<NotificationResponse> items, String nextCursor) {

    public static NotificationPageResponse from(Page<NotificationEvent> page) {
        return new NotificationPageResponse(
            page.items().stream().map(NotificationResponse::from).toList(),
            page.nextCursor());
    }
}
