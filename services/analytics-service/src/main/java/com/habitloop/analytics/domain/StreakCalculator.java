package com.habitloop.analytics.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

public final class StreakCalculator {

    private StreakCalculator() {}

    public static ActivityStatistics calculate(
            Collection<LocalDate> doneDates, Collection<LocalDate> missedDates, LocalDate today) {
        Set<LocalDate> done = new HashSet<>(doneDates);
        Set<LocalDate> missed = new HashSet<>(missedDates);
        missed.removeAll(done);

        TreeSet<LocalDate> sortedDone = new TreeSet<>(done);
        int longest = longest(sortedDone);
        int current = current(sortedDone, today);
        int total = done.size() + missed.size();
        double rate = total == 0 ? 0.0 : (double) done.size() / total;
        return new ActivityStatistics(done.size(), missed.size(), rate, current, longest);
    }

    private static int longest(TreeSet<LocalDate> dates) {
        int longest = 0;
        int current = 0;
        LocalDate previous = null;
        for (LocalDate date : dates) {
            current = previous != null && previous.plusDays(1).equals(date) ? current + 1 : 1;
            longest = Math.max(longest, current);
            previous = date;
        }
        return longest;
    }

    private static int current(TreeSet<LocalDate> dates, LocalDate today) {
        LocalDate end = dates.contains(today) ? today : today.minusDays(1);
        if (!dates.contains(end)) {
            return 0;
        }
        int count = 0;
        while (dates.contains(end)) {
            count++;
            end = end.minusDays(1);
        }
        return count;
    }
}
