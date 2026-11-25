package com.habitloop.analytics.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

class StreakCalculatorTest {

    @Test
    void doneWinsOverMissedAndCurrentStreakMayEndYesterday() {
        LocalDate today = LocalDate.of(2026, 11, 25);

        ActivityStatistics statistics = StreakCalculator.calculate(
                List.of(today.minusDays(1), today.minusDays(2)),
                List.of(today.minusDays(1), today.minusDays(3)),
                today);

        assertThat(statistics.done()).isEqualTo(2);
        assertThat(statistics.missed()).isEqualTo(1);
        assertThat(statistics.completionRate()).isEqualTo(2.0 / 3.0);
        assertThat(statistics.currentStreak()).isEqualTo(2);
        assertThat(statistics.longestStreak()).isEqualTo(2);
    }

    @Test
    void currentStreakIsZeroWhenMostRecentCompletionIsOlderThanYesterday() {
        LocalDate today = LocalDate.of(2026, 11, 25);

        ActivityStatistics statistics =
                StreakCalculator.calculate(List.of(today.minusDays(2), today.minusDays(3)), List.of(), today);

        assertThat(statistics.currentStreak()).isZero();
        assertThat(statistics.longestStreak()).isEqualTo(2);
    }
}
