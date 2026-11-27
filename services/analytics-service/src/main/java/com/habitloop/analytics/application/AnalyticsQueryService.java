package com.habitloop.analytics.application;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.habitloop.analytics.application.AnalyticsResponses.ActivitySummary;
import com.habitloop.analytics.application.AnalyticsResponses.ActivityTiming;
import com.habitloop.analytics.application.AnalyticsResponses.ChallengeMemberProgress;
import com.habitloop.analytics.application.AnalyticsResponses.ChallengeProgress;
import com.habitloop.analytics.application.AnalyticsResponses.DailyCount;
import com.habitloop.analytics.application.AnalyticsResponses.SignupCohort;
import com.habitloop.analytics.domain.ActivityStatistics;
import com.habitloop.analytics.domain.StreakCalculator;
import com.habitloop.analytics.infrastructure.persistence.AnalyticsStore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

@Service
public class AnalyticsQueryService {

    private final AnalyticsStore store;

    public AnalyticsQueryService(AnalyticsStore store) {
        this.store = store;
    }

    public List<ActivitySummary> summary(UUID tenantId, UUID userId) {
        List<ActivitySummary> summaries = new ArrayList<>();
        for (Map<String, AttributeValue> item : activities(tenantId, userId)) {
            UUID activityId = activityId(item);
            ActivityStatistics stats = statistics(item, today(item));
            summaries.add(new ActivitySummary(
                    activityId,
                    stats.done(),
                    stats.missed(),
                    stats.completionRate(),
                    stats.currentStreak(),
                    stats.longestStreak()));
        }
        return summaries;
    }

    public List<DailyCount> trends(UUID tenantId, UUID userId, int days, List<UUID> activityIds) {
        Set<UUID> selectedActivityIds = activityIds == null ? null : new HashSet<>(activityIds);
        List<Map<String, AttributeValue>> activities = activities(tenantId, userId).stream()
                .filter(item -> selectedActivityIds == null || selectedActivityIds.contains(activityId(item)))
                .toList();
        ZoneId timezone = activities.stream()
                .filter(item -> text(item.get("updatedAt"), null) != null)
                .max(Comparator.comparing(item -> Instant.parse(item.get("updatedAt").s())))
                .map(AnalyticsQueryService::zone)
                .orElse(ZoneId.of("UTC"));
        LocalDate today = LocalDate.now(timezone);
        LocalDate start = today.minusDays(days - 1L);
        Map<LocalDate, int[]> totals = new HashMap<>();
        for (int offset = 0; offset < days; offset++) {
            totals.put(start.plusDays(offset), new int[2]);
        }
        for (Map<String, AttributeValue> item : activities) {
            Set<LocalDate> done = dates(item.get("doneDates"));
            Set<LocalDate> missed = dates(item.get("missedDates"));
            missed.removeAll(done);
            for (LocalDate date : done) {
                int[] count = totals.get(date);
                if (count != null) {
                    count[0]++;
                }
            }
            for (LocalDate date : missed) {
                int[] count = totals.get(date);
                if (count != null) {
                    count[1]++;
                }
            }
        }
        return totals.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new DailyCount(entry.getKey(), entry.getValue()[0], entry.getValue()[1]))
                .toList();
    }

    public ActivityTiming timing(UUID tenantId, UUID userId, UUID activityId) {
        Map<String, AttributeValue> item = activity(tenantId, userId, activityId);
        Map<Integer, Long> hours = new HashMap<>();
        AttributeValue hourCounts = item.get("hourCounts");
        if (hourCounts != null && hourCounts.m() != null) {
            hourCounts.m().forEach((hour, count) -> hours.put(Integer.parseInt(hour), Long.parseLong(count.n())));
        }
        return new ActivityTiming(Map.copyOf(hours), text(item.get("timezone"), "UTC"));
    }

    public ChallengeProgress challengeProgress(UUID tenantId, UUID callerId, UUID challengeId) {
        List<Map<String, AttributeValue>> members =
                store.query("TENANT#" + tenantId + "#CHALLENGE#" + challengeId);
        Map<String, AttributeValue> caller = members.stream()
                .filter(item -> ("MEMBER#" + callerId).equals(text(item.get(AnalyticsStore.SK), "")))
                .findFirst()
                .orElseThrow(AnalyticsQueryService::notFound);
        if (caller.containsKey("leftAt")) {
            throw notFound();
        }

        List<ChallengeMemberProgress> progress = new ArrayList<>();
        for (Map<String, AttributeValue> member : members) {
            if (!member.containsKey("joinedAt") || member.get("activityId") == null) {
                continue;
            }
            UUID userId = UUID.fromString(member.get(AnalyticsStore.SK).s().substring("MEMBER#".length()));
            UUID activityId = UUID.fromString(member.get("activityId").s());
            Map<String, AttributeValue> activity = store.get(userPk(tenantId, userId), "ACTIVITY#" + activityId)
                    .orElse(Map.of());
            ZoneId zone = zone(activity);
            LocalDate from = Instant.parse(member.get("joinedAt").s()).atZone(zone).toLocalDate();
            LocalDate through = member.containsKey("leftAt")
                    ? Instant.parse(member.get("leftAt").s()).atZone(zone).toLocalDate()
                    : LocalDate.now(zone);
            long doneDays = dates(activity.get("doneDates")).stream()
                    .filter(date -> !date.isBefore(from) && !date.isAfter(through))
                    .count();
            progress.add(new ChallengeMemberProgress(userId, Math.toIntExact(doneDays)));
        }
        progress.sort((left, right) -> left.userId().compareTo(right.userId()));
        return new ChallengeProgress(challengeId, List.copyOf(progress));
    }

    public List<SignupCohort> cohorts(UUID tenantId) {
        Map<LocalDate, int[]> cohorts = new HashMap<>();
        for (Map<String, AttributeValue> user : store.query("TENANT#" + tenantId + "#USERS")) {
            AttributeValue firstSeen = user.get("firstSeenDate");
            if (firstSeen == null || firstSeen.s() == null) {
                continue;
            }
            LocalDate signupDate = LocalDate.parse(firstSeen.s());
            LocalDate week = signupDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            int[] counts = cohorts.computeIfAbsent(week, ignored -> new int[2]);
            counts[0]++;

            String sortKey = text(user.get(AnalyticsStore.SK), "");
            if (!sortKey.startsWith("USER#")) {
                continue;
            }
            UUID userId = UUID.fromString(sortKey.substring("USER#".length()));
            boolean active = activities(tenantId, userId).stream().anyMatch(activity -> {
                Set<LocalDate> activityDates = dates(activity.get("doneDates"));
                activityDates.addAll(dates(activity.get("missedDates")));
                ZoneId zone = zone(activity);
                LocalDate localToday = LocalDate.now(zone);
                LocalDate localStart = localToday.minusDays(6);
                return activityDates.stream().anyMatch(date -> !date.isBefore(localStart) && !date.isAfter(localToday));
            });
            if (active) {
                counts[1]++;
            }
        }
        return cohorts.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new SignupCohort(
                        entry.getKey(),
                        entry.getValue()[0],
                        entry.getValue()[0] == 0 ? 0.0 : 100.0 * entry.getValue()[1] / entry.getValue()[0]))
                .toList();
    }

    private Map<String, AttributeValue> activity(UUID tenantId, UUID userId, UUID activityId) {
        return store.get(userPk(tenantId, userId), "ACTIVITY#" + activityId).orElseThrow(AnalyticsQueryService::notFound);
    }

    private List<Map<String, AttributeValue>> activities(UUID tenantId, UUID userId) {
        return store.query(userPk(tenantId, userId)).stream()
                .filter(item -> text(item.get(AnalyticsStore.SK), "").startsWith("ACTIVITY#"))
                .toList();
    }

    private static ActivityStatistics statistics(Map<String, AttributeValue> item, LocalDate today) {
        return StreakCalculator.calculate(dates(item.get("doneDates")), dates(item.get("missedDates")), today);
    }

    private static UUID activityId(Map<String, AttributeValue> item) {
        return UUID.fromString(item.get(AnalyticsStore.SK).s().substring("ACTIVITY#".length()));
    }

    private static LocalDate today(Map<String, AttributeValue> item) {
        return LocalDate.now(zone(item));
    }

    private static ZoneId zone(Map<String, AttributeValue> item) {
        return ZoneId.of(text(item.get("timezone"), "UTC"));
    }

    private static Set<LocalDate> dates(AttributeValue value) {
        Set<LocalDate> result = new HashSet<>();
        if (value != null && value.ss() != null) {
            value.ss().forEach(date -> result.add(LocalDate.parse(date)));
        }
        return result;
    }

    private static String text(AttributeValue value, String fallback) {
        return value == null || value.s() == null ? fallback : value.s();
    }

    private static String userPk(UUID tenantId, UUID userId) {
        return "TENANT#" + tenantId + "#USER#" + userId;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Analytics resource not found.");
    }
}
