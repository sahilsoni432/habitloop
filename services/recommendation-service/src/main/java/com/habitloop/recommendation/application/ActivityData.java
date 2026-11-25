package com.habitloop.recommendation.application;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import com.habitloop.recommendation.domain.ScheduleFrequency;

public record ActivityData(
        UUID id,
        ScheduleFrequency frequency,
        List<Integer> daysOfWeek,
        LocalTime preferredTime,
        String timezone,
        String status) {

    public ActivityData {
        daysOfWeek = List.copyOf(daysOfWeek);
    }
}
