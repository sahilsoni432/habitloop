package com.habitloop.integration.application;

import com.habitloop.integration.domain.DeviceEventType;
import com.habitloop.integration.domain.DeviceEventValueUnit;
import com.habitloop.integration.domain.IntegrationProvider;
import java.time.Instant;
import java.util.UUID;

public record DeviceEventReceived(
        UUID tenantId,
        UUID userId,
        UUID connectionId,
        UUID activityId,
        UUID rawEventId,
        IntegrationProvider provider,
        String externalEventId,
        DeviceEventType eventType,
        Instant occurredAt,
        Integer value,
        DeviceEventValueUnit valueUnit) {
}
