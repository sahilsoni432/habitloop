package com.habitloop.common.idempotency;

import java.util.UUID;
import java.util.regex.Pattern;

public final class IdempotencyKeys {

    public static final int MAX_LENGTH = 255;
    private static final Pattern VALID_KEY = Pattern.compile("[A-Za-z0-9._:-]{1,255}");

    private IdempotencyKeys() {
    }

    public static String validateHeader(String value) {
        if (value == null || !VALID_KEY.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Idempotency-Key must contain 1-255 letters, digits, periods, underscores, colons, or hyphens.");
        }
        return value;
    }

    public static String fromEventId(UUID eventId) {
        if (eventId == null) {
            throw new IllegalArgumentException("Event ID is required to derive an idempotency key.");
        }
        return eventId.toString();
    }
}
