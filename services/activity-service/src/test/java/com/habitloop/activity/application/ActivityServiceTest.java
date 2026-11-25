package com.habitloop.activity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;

import com.habitloop.activity.domain.ActivityFrequency;
import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;
import com.habitloop.activity.infrastructure.persistence.ActivityEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogRepository;
import com.habitloop.activity.infrastructure.persistence.ActivityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ActivityServiceTest {

    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    @Mock
    private ActivityRepository activityRepository;

    @Mock
    private ActivityLogRepository activityLogRepository;

    @Mock
    private ActivityLogWriter activityLogWriter;

    private ActivityService activityService;
    private ActivityEntity activity;

    @BeforeEach
    void setUp() {
        activityService = new ActivityService(activityRepository, activityLogRepository, activityLogWriter);
        activity = new ActivityEntity(
                TENANT_ID, USER_ID, "Walk", null, ActivityFrequency.DAILY, "", LocalTime.NOON, "UTC");
    }

    @Test
    void duplicateIdempotencyKeyReturnsExistingLogWithoutWritingOrPublishingAgain() {
        ActivityLogEntity existing = new ActivityLogEntity(
                TENANT_ID,
                activity.getId(),
                USER_ID,
                ActivityLogStatus.DONE,
                LocalDate.parse("2026-11-25"),
                Instant.parse("2026-11-25T10:00:00Z"),
                "UTC",
                ActivityLogSource.UI,
                "request-1");
        when(activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                        activity.getId(), TENANT_ID, USER_ID))
                .thenReturn(Optional.of(activity));
        when(activityLogRepository.findByTenantIdAndIdempotencyKey(TENANT_ID, "request-1"))
                .thenReturn(Optional.of(existing));

        ActivityLogResult result = activityService.createLog(
                TENANT_ID,
                USER_ID,
                activity.getId().toString(),
                new CreateActivityLogRequest(
                        ActivityLogStatus.MISSED, LocalDate.parse("2026-11-24"), ActivityLogSource.DEVICE),
                "request-1");

        assertThat(result.created()).isFalse();
        assertThat(result.log().status()).isEqualTo(ActivityLogStatus.DONE);
        assertThat(result.log().idempotencyKey()).isEqualTo("request-1");
        verify(activityLogWriter, never()).create(
                any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void uniqueViolationRaceReturnsTheExistingLog() {
        ActivityLogEntity existing = new ActivityLogEntity(
                TENANT_ID,
                activity.getId(),
                USER_ID,
                ActivityLogStatus.DONE,
                LocalDate.parse("2026-11-25"),
                Instant.parse("2026-11-25T10:00:00Z"),
                "UTC",
                ActivityLogSource.UI,
                "request-race");
        when(activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                        activity.getId(), TENANT_ID, USER_ID))
                .thenReturn(Optional.of(activity));
        when(activityLogRepository.findByTenantIdAndIdempotencyKey(TENANT_ID, "request-race"))
                .thenReturn(Optional.empty(), Optional.of(existing));
        when(activityLogWriter.create(
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        ActivityLogResult result = activityService.createLog(
                TENANT_ID,
                USER_ID,
                activity.getId().toString(),
                new CreateActivityLogRequest(
                        ActivityLogStatus.DONE, LocalDate.parse("2026-11-25"), ActivityLogSource.UI),
                "request-race");

        assertThat(result.created()).isFalse();
        assertThat(result.log().idempotencyKey()).isEqualTo("request-race");
    }

    @Test
    void deviceLogUsesActivityTimezoneDateAndPreservesOccurrenceInstant() {
        Instant occurredAt = Instant.parse("2026-11-24T20:00:00Z");
        activity = new ActivityEntity(
                TENANT_ID, USER_ID, "Walk", null, ActivityFrequency.DAILY, "", LocalTime.NOON, "Asia/Kolkata");
        when(activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                        activity.getId(), TENANT_ID, USER_ID))
                .thenReturn(Optional.of(activity));
        when(activityLogRepository.findByTenantIdAndIdempotencyKey(TENANT_ID, "device:event-1"))
                .thenReturn(Optional.empty());

        ActivityLogResult result = activityService.createDeviceLog(
                TENANT_ID, USER_ID, activity.getId().toString(), ActivityLogStatus.DONE, occurredAt, "device:event-1");

        assertThat(result.created()).isTrue();
        verify(activityLogWriter).create(
                TENANT_ID,
                USER_ID,
                activity.getId(),
                ActivityLogStatus.DONE,
                LocalDate.parse("2026-11-25"),
                occurredAt,
                "Asia/Kolkata",
                ActivityLogSource.DEVICE,
                "device:event-1");
    }

    @Test
    void ownerScopedLookupReturnsNotFoundForAnotherUsersActivity() {
        when(activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(
                        activity.getId(), TENANT_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> activityService.get(TENANT_ID, USER_ID, activity.getId().toString()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
    }
}
