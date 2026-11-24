package com.habitloop.integration.application;

import com.habitloop.integration.domain.DeviceEventType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record DeviceEventRequest(
        @NotBlank @Size(max = 200) String externalEventId,
        @NotNull DeviceEventType eventType,
        @NotNull Instant occurredAt,
        Integer value) {
}
