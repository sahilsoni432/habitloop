package com.habitloop.activity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityFrequency;
import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;
import com.habitloop.activity.infrastructure.persistence.ActivityEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogRepository;
import com.habitloop.common.events.DomainEventPublisher;
import com.habitloop.common.events.EventEnvelope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ActivityLoggedRelayTest {

    @Mock
    private ActivityLogRepository activityLogRepository;

    @Mock
    private DomainEventPublisher domainEventPublisher;

    @Mock
    private ActivityLogPublicationMarker publicationMarker;

    @Test
    void aFailedPublishDoesNotStopTheBatchAndSuccessfulLogsAreMarked() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        ActivityEntity activity = new ActivityEntity(
                tenantId, userId, "Read", null, ActivityFrequency.DAILY, "", LocalTime.NOON, "UTC");
        ActivityLogEntity failedLog = new ActivityLogEntity(
                tenantId,
                activity.getId(),
                userId,
                ActivityLogStatus.DONE,
                LocalDate.parse("2026-11-25"),
                Instant.parse("2026-11-24T20:00:00Z"),
                "Asia/Kolkata",
                ActivityLogSource.UI,
                "first");
        ActivityLogEntity successfulLog = new ActivityLogEntity(
                tenantId,
                activity.getId(),
                userId,
                ActivityLogStatus.DONE,
                LocalDate.parse("2026-11-25"),
                Instant.parse("2026-11-24T20:00:00Z"),
                "Asia/Kolkata",
                ActivityLogSource.UI,
                "second");
        when(activityLogRepository
                        .findTop100ByPublishedAtIsNullAndCreatedAtBeforeOrderByCreatedAtAsc(any()))
                .thenReturn(List.of(failedLog, successfulLog));
        doThrow(new IllegalStateException("publisher unavailable"))
                .doNothing()
                .when(domainEventPublisher)
                .publish(any(EventEnvelope.class));

        ActivityLoggedRelay relay = new ActivityLoggedRelay(
                activityLogRepository,
                new ActivityLoggedPublisher(domainEventPublisher),
                publicationMarker);
        relay.relayUnpublishedLogs();

        org.mockito.ArgumentCaptor<EventEnvelope> eventCaptor =
                org.mockito.ArgumentCaptor.forClass(EventEnvelope.class);
        verify(domainEventPublisher, times(2)).publish(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues().get(1).payload())
                .isEqualTo(new ActivityLoggedPayload(
                        activity.getId(),
                        successfulLog.getId(),
                        ActivityLogStatus.DONE,
                        LocalDate.parse("2026-11-25"),
                        Instant.parse("2026-11-24T20:00:00Z"),
                        "Asia/Kolkata",
                        ActivityLogSource.UI));
        verify(publicationMarker, never()).markPublished(failedLog.getId());
        verify(publicationMarker).markPublished(successfulLog.getId());
    }
}
