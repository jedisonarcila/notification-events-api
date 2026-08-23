package com.cobre.notifications.api.application.config;

/**
 * Metric name constants for this API's Micrometer instrumentation. Per the constitution, no
 * metric emitted by this service may carry a tag dimension other than {@code client_id} and
 * {@code event_type} — never anything higher-cardinality (e.g. notification_event_id,
 * subscription_id, webhook_url).
 */
public final class MetricsConfig {

    public static final String NOTIFICATIONS_VIEWED = "notification_events.viewed";
    public static final String NOTIFICATIONS_REPLAY_ACCEPTED = "notification_events.replay.accepted";
    public static final String SUBSCRIPTIONS_CREATED = "subscriptions.created";

    public static final String TAG_CLIENT_ID = "client_id";
    public static final String TAG_EVENT_TYPE = "event_type";

    private MetricsConfig() {
    }
}
