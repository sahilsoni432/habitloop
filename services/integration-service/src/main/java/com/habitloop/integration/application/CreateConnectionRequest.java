package com.habitloop.integration.application;

import com.habitloop.integration.domain.IntegrationProvider;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateConnectionRequest(@NotNull IntegrationProvider provider, @NotNull UUID activityId) {
}
