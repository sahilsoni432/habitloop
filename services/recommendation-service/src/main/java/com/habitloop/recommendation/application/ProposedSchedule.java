package com.habitloop.recommendation.application;

import java.time.LocalTime;
import java.util.List;

import com.habitloop.recommendation.domain.ScheduleFrequency;

public record ProposedSchedule(
        ScheduleFrequency frequency,
        List<Integer> daysOfWeek,
        LocalTime preferredTime,
        String timezone) {

    public ProposedSchedule {
        daysOfWeek = List.copyOf(daysOfWeek);
    }
}
