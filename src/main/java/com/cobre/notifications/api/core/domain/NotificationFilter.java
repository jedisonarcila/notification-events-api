package com.cobre.notifications.api.core.domain;

import java.time.Instant;

/**
 * Filter criteria for listing a client's notifications. {@code from}/{@code to}/{@code status}
 * are all optional (null means "no bound" / "any status"). {@code limit} is always resolved to a
 * concrete value (default/max applied) before reaching the repository.
 */
public record NotificationFilter(Instant from, Instant to, DeliveryStatus status, int limit) {
}
