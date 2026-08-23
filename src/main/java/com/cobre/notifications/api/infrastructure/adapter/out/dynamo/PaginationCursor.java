package com.cobre.notifications.api.infrastructure.adapter.out.dynamo;

import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Encodes/decodes DynamoDB's {@code LastEvaluatedKey} as the opaque pagination cursor exposed to
 * API clients. Clients only ever see the base64 string; they never need to know its shape. All of
 * our key attributes are plain strings, so this only needs to round-trip String (S) values.
 */
final class PaginationCursor {

    // Control characters, never expected inside our own key attribute values (client_id,
    // delivery_date, sk, notification_event_id), used purely as internal field delimiters.
    private static final char ENTRY_SEPARATOR = (char) 2;
    private static final char KV_SEPARATOR = (char) 1;

    private PaginationCursor() {
    }

    static String encode(Map<String, AttributeValue> lastEvaluatedKey) {
        StringBuilder raw = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, AttributeValue> entry : lastEvaluatedKey.entrySet()) {
            if (!first) {
                raw.append(ENTRY_SEPARATOR);
            }
            raw.append(entry.getKey()).append(KV_SEPARATOR).append(entry.getValue().s());
            first = false;
        }
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(raw.toString().getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, AttributeValue> decode(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            Map<String, AttributeValue> result = new LinkedHashMap<>();
            for (String entry : raw.split(String.valueOf(ENTRY_SEPARATOR))) {
                int sep = entry.indexOf(KV_SEPARATOR);
                if (sep <= 0 || sep == entry.length() - 1) {
                    throw new IllegalArgumentException("malformed cursor entry");
                }
                String key = entry.substring(0, sep);
                String value = entry.substring(sep + 1);
                result.put(key, AttributeValue.builder().s(value).build());
            }
            if (result.isEmpty()) {
                throw new IllegalArgumentException("empty cursor");
            }
            return result;
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("cursor is malformed");
        }
    }
}
