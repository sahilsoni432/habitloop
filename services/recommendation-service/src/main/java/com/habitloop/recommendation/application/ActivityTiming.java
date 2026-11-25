package com.habitloop.recommendation.application;

import java.util.Map;

public record ActivityTiming(Map<Integer, Long> hourCounts, String timezone) {

    public ActivityTiming {
        hourCounts = Map.copyOf(hourCounts);
    }

    public long sampleCount() {
        return hourCounts.entrySet().stream()
                .filter(entry -> entry.getKey() >= 0 && entry.getKey() < 24)
                .map(Map.Entry::getValue)
                .filter(count -> count != null && count > 0)
                .mapToLong(Long::longValue)
                .sum();
    }
}
