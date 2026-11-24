package com.habitloop.integration.application;

import com.habitloop.integration.domain.DeviceEventType;
import com.habitloop.integration.domain.DeviceEventValueUnit;
import java.time.Instant;
import java.util.UUID;

public record DeviceEventResponse(
        UUID id,
        UUID connectionId,
        String externalEventId,
        DeviceEventType eventType,
        Instant occurredAt,
        Integer value,
        DeviceEventValueUnit valueUnit,
        Instant receivedAt) {
}
