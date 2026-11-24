package com.habitloop.activity.application;

import java.time.LocalDate;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;

public record ActivityLoggedPayload(
        UUID activityId,
        UUID logId,
        ActivityLogStatus status,
        LocalDate loggedFor,
        ActivityLogSource source) {
}
