package com.habitloop.activity.application;

import java.time.LocalDate;

import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;
import jakarta.validation.constraints.NotNull;

public record CreateActivityLogRequest(
        @NotNull ActivityLogStatus status,
        @NotNull LocalDate loggedFor,
        @NotNull ActivityLogSource source) {
}
