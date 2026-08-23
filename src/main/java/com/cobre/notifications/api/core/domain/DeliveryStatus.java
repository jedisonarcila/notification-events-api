package com.cobre.notifications.api.core.domain;

/**
 * Terminal delivery outcome. No intermediate value exists here on purpose:
 * in-flight notifications live only in SQS and are never exposed by this API.
 */
public enum DeliveryStatus {
    COMPLETED,
    FAILED
}
