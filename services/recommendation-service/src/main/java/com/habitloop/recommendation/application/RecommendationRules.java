package com.habitloop.recommendation.application;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.habitloop.recommendation.domain.RecommendationType;
import com.habitloop.recommendation.domain.ScheduleFrequency;
import org.springframework.stereotype.Component;

@Component
public class RecommendationRules {

    private static final List<Integer> CUSTOM_LOW_FREQUENCY_DAYS = List.of(1, 3, 5);

    public List<RuleRecommendation> evaluate(
            ActivityData activity, ActivitySummary summary, ActivityTiming timing) {
        if (!"ACTIVE".equals(activity.status())) {
            return List.of();
        }

        List<RuleRecommendation> recommendations = new ArrayList<>();
        if (timing != null && timing.sampleCount() >= 3) {
            int bestWindowStart = bestWindowStart(timing.hourCounts());
            LocalTime proposedTime = LocalTime.of(bestWindowStart, 0);
            if (hoursApart(activity.preferredTime(), proposedTime) >= 1.0) {
                recommendations.add(new RuleRecommendation(
                        RecommendationType.TIMING,
                        new ProposedSchedule(
                                activity.frequency(), activity.daysOfWeek(), proposedTime, activity.timezone()),
                        "Completed logs peak from %s to %s (%d samples), at least one hour from your preferred time."
                                .formatted(
                                        proposedTime,
                                        proposedTime.plusHours(2),
                                        timing.sampleCount()),
                        confidence(Math.min(0.99, 0.6 + 0.05 * (timing.sampleCount() - 3))),
                        "RULES"));
            }
        }

        if (summary != null) {
            if (activity.frequency() == ScheduleFrequency.DAILY
                    && summary.loggedDays() >= 7
                    && summary.completionRate() < 0.5) {
                recommendations.add(new RuleRecommendation(
                        RecommendationType.FREQUENCY,
                        new ProposedSchedule(
                                ScheduleFrequency.CUSTOM,
                                CUSTOM_LOW_FREQUENCY_DAYS,
                                activity.preferredTime(),
                                activity.timezone()),
                        "Completion was below 50%% across %d logged days; a Monday, Wednesday, Friday schedule may be easier to sustain."
                                .formatted(summary.loggedDays()),
                        clampConfidence(0.6 + (0.5 - summary.completionRate()) * 0.4),
                        "RULES"));
            } else if ((activity.frequency() == ScheduleFrequency.WEEKLY
                            || activity.frequency() == ScheduleFrequency.CUSTOM)
                    && summary.completionRate() >= 0.85
                    && summary.currentStreak() >= 7) {
                List<Integer> expandedDays = addOneDay(activity.daysOfWeek());
                if (expandedDays.size() > activity.daysOfWeek().size()) {
                    recommendations.add(new RuleRecommendation(
                            RecommendationType.FREQUENCY,
                            new ProposedSchedule(
                                    activity.frequency(),
                                    expandedDays,
                                    activity.preferredTime(),
                                    activity.timezone()),
                            "Completion is %.0f%% with a %d-day streak; add one day to your schedule."
                                    .formatted(summary.completionRate() * 100, summary.currentStreak()),
                            clampConfidence(
                                    0.65 + (summary.completionRate() - 0.85) * 0.5
                                            + Math.min(0.15, (summary.currentStreak() - 7) * 0.01)),
                            "RULES"));
                }
            }
        }

        return List.copyOf(recommendations);
    }

    static int bestWindowStart(Map<Integer, Long> counts) {
        long bestCount = -1;
        int bestStart = 0;
        for (int start = 0; start < 24; start++) {
            long count = Math.max(0, counts.getOrDefault(start, 0L))
                    + Math.max(0, counts.getOrDefault((start + 1) % 24, 0L));
            if (count > bestCount) {
                bestCount = count;
                bestStart = start;
            }
        }
        return bestStart;
    }

    private static List<Integer> addOneDay(List<Integer> daysOfWeek) {
        List<Integer> expanded = new ArrayList<>(daysOfWeek);
        for (int day = 1; day <= 7; day++) {
            if (!expanded.contains(day)) {
                expanded.add(day);
                expanded.sort(Integer::compareTo);
                return List.copyOf(expanded);
            }
        }
        return List.copyOf(expanded);
    }

    private static double hoursApart(LocalTime first, LocalTime second) {
        int firstMinute = first.getHour() * 60 + first.getMinute();
        int secondMinute = second.getHour() * 60 + second.getMinute();
        int difference = Math.abs(firstMinute - secondMinute);
        return Math.min(difference, 24 * 60 - difference) / 60.0;
    }

    private static double clampConfidence(double confidence) {
        return confidence(Math.max(0, Math.min(1, confidence)));
    }

    private static double confidence(double confidence) {
        return Math.round(confidence * 100.0) / 100.0;
    }
}
