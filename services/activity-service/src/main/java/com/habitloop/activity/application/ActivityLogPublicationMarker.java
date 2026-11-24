package com.habitloop.activity.application;

import java.time.Instant;
import java.util.UUID;

import com.habitloop.activity.infrastructure.persistence.ActivityLogEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityLogPublicationMarker {

    private final ActivityLogRepository activityLogRepository;

    public ActivityLogPublicationMarker(ActivityLogRepository activityLogRepository) {
        this.activityLogRepository = activityLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markPublished(UUID logId) {
        ActivityLogEntity log = activityLogRepository.findById(logId)
                .orElseThrow(() -> new IllegalStateException("Activity log disappeared before publication tracking."));
        if (log.getPublishedAt() == null) {
            log.markPublished(Instant.now());
        }
    }
}
