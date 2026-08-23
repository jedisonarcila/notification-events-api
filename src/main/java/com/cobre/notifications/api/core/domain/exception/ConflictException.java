package com.cobre.notifications.api.core.domain.exception;

/**
 * Raised when a request conflicts with the current state of a resource — e.g. replaying an
 * already-completed notification, or creating an exact-duplicate subscription.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
