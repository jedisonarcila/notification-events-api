package com.cobre.notifications.api.infrastructure.adapter.out.dynamo;

import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaginationCursorTest {

    @Test
    void roundTripsAKeyMap() {
        Map<String, AttributeValue> key = Map.of(
            "client_id", AttributeValue.builder().s("client-a").build(),
            "sk", AttributeValue.builder().s("2026-08-01T00:00:00Z#evt-1").build());

        String cursor = PaginationCursor.encode(key);
        Map<String, AttributeValue> decoded = PaginationCursor.decode(cursor);

        assertThat(decoded.get("client_id").s()).isEqualTo("client-a");
        assertThat(decoded.get("sk").s()).isEqualTo("2026-08-01T00:00:00Z#evt-1");
    }

    @Test
    void rejectsAMalformedCursor() {
        assertThatThrownBy(() -> PaginationCursor.decode("not-a-valid-cursor!!"))
            .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void rejectsAnEmptyCursor() {
        assertThatThrownBy(() -> PaginationCursor.decode(""))
            .isInstanceOf(InvalidRequestException.class);
    }
}
