package com.cobre.notifications.api.infrastructure.adapter.in.rest;

/** Request DTO for PUT /subscriptions/{subscriptionId}. */
public record UpdateSubscriptionRequest(String webhookUrl) {
}
