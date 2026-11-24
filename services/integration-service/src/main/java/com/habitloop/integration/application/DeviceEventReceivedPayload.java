package com.habitloop.integration.application;

import com.habitloop.integration.domain.DeviceEventType;
import com.habitloop.integration.domain.DeviceEventValueUnit;
import com.habitloop.integration.domain.IntegrationProvider;
import java.time.Instant;
import java.util.UUID;

public record DeviceEventReceivedPayload(
        UUID connectionId,
        UUID activityId,
        IntegrationProvider provider,
        String externalEventId,
        DeviceEventType eventType,
        Instant occurredAt,
        Integer value,
        DeviceEventValueUnit valueUnit) {
}
