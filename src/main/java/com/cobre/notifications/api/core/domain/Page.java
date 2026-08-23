package com.cobre.notifications.api.core.domain;

import java.util.List;

/**
 * Generic pagination envelope. {@code nextCursor} is null when there is no further page.
 */
public record Page<T>(List<T> items, String nextCursor) {

    public static <T> Page<T> of(List<T> items, String nextCursor) {
        return new Page<>(items, nextCursor);
    }

    public boolean hasNextPage() {
        return nextCursor != null;
    }
}
