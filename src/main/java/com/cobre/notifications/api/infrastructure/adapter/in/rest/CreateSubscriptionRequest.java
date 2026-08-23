package com.cobre.notifications.api.infrastructure.adapter.in.rest;

/** Request DTO for POST /subscriptions. Any client_id in the raw request body is ignored. */
public record CreateSubscriptionRequest(String eventType, String webhookUrl) {
}
