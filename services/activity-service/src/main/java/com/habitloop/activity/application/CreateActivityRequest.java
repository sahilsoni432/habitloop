package com.habitloop.activity.application;

import java.time.LocalTime;
import java.util.List;

import com.habitloop.activity.domain.ActivityFrequency;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateActivityRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 1000) String description,
        @NotNull ActivityFrequency frequency,
        @NotNull List<Integer> daysOfWeek,
        @NotNull LocalTime preferredTime,
        @NotBlank @Size(max = 100) String timezone) {
}
