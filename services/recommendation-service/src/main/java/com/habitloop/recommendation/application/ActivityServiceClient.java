package com.habitloop.recommendation.application;

import java.util.List;
import java.util.UUID;

public interface ActivityServiceClient {

    List<ActivityData> activities(String accessToken);

    void updateSchedule(UUID activityId, ProposedSchedule schedule, String accessToken);
}
