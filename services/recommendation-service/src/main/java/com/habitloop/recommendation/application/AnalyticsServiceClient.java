package com.habitloop.recommendation.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalyticsServiceClient {

    List<ActivitySummary> summaries(String accessToken);

    Optional<ActivityTiming> timing(UUID activityId, String accessToken);
}
