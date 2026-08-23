package com.cobre.notifications.api.core.domain.exception;

/**
 * Raised when caller-supplied input fails a domain validation rule (e.g. an unsafe webhook URL,
 * an inverted date range, a malformed pagination cursor). The message must never leak internal
 * details (e.g. the specific private IP a webhook URL resolved to).
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
