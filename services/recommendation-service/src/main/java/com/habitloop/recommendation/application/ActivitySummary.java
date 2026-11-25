package com.habitloop.recommendation.application;

import java.util.UUID;

public record ActivitySummary(
        UUID activityId,
        int done,
        int missed,
        double completionRate,
        int currentStreak,
        int longestStreak) {

    public int loggedDays() {
        return done + missed;
    }
}
