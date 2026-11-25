package com.habitloop.analytics.domain;

public record ActivityStatistics(int done, int missed, double completionRate, int currentStreak, int longestStreak) {
}
