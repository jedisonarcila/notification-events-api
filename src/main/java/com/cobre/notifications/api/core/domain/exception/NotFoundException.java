package com.cobre.notifications.api.core.domain.exception;

/**
 * Raised when a requested resource does not exist for the caller's client_id — either because it
 * truly does not exist, or because it belongs to a different client. The two cases are
 * intentionally indistinguishable to the caller (A01: never reveal existence of another tenant's
 * data).
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
