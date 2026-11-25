package com.habitloop.analytics.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AnalyticsResponses {

    private AnalyticsResponses() {}

    public record ActivitySummary(
            UUID activityId,
            int done,
            int missed,
            double completionRate,
            int currentStreak,
            int longestStreak) {}

    public record DailyCount(LocalDate date, int done, int missed) {}

    public record ActivityTiming(Map<Integer, Long> hourCounts, String timezone) {}

    public record ChallengeMemberProgress(UUID userId, int doneDays) {}

    public record ChallengeProgress(UUID challengeId, List<ChallengeMemberProgress> members) {}

    public record SignupCohort(LocalDate weekOf, int users, double activeLast7DaysPercent) {}
}
