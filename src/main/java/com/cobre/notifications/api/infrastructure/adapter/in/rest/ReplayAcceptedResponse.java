package com.cobre.notifications.api.infrastructure.adapter.in.rest;

/** Response DTO confirming a replay was accepted for async processing (never that it completed). */
public record ReplayAcceptedResponse(String notificationEventId, String status) {

    public static ReplayAcceptedResponse of(String notificationEventId) {
        return new ReplayAcceptedResponse(notificationEventId, "REPLAY_ACCEPTED");
    }
}
