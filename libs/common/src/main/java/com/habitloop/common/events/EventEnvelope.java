package com.habitloop.common.events;

import java.time.Instant;
import java.util.UUID;

public record EventEnvelope(
        UUID eventId,
        String type,
        int version,
        UUID tenantId,
        String userId,
        Instant occurredAt,
        String source,
        Object payload) {
}
