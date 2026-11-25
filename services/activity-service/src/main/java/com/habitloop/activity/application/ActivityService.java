package com.habitloop.activity.application;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import com.habitloop.activity.domain.ActivityFrequency;
import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;
import com.habitloop.activity.infrastructure.persistence.ActivityEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogEntity;
import com.habitloop.activity.infrastructure.persistence.ActivityLogRepository;
import com.habitloop.activity.infrastructure.persistence.ActivityRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ActivityService {

    private final ActivityRepository activityRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ActivityLogWriter activityLogWriter;

    public ActivityService(
            ActivityRepository activityRepository,
            ActivityLogRepository activityLogRepository,
            ActivityLogWriter activityLogWriter) {
        this.activityRepository = activityRepository;
        this.activityLogRepository = activityLogRepository;
        this.activityLogWriter = activityLogWriter;
    }

    @Transactional
    public ActivityResponse create(UUID tenantId, UUID userId, CreateActivityRequest request) {
        validateSchedule(request.frequency(), request.daysOfWeek(), request.timezone());
        ActivityEntity activity = new ActivityEntity(
                tenantId,
                userId,
                request.name().trim(),
                normalizeDescription(request.description()),
                request.frequency(),
                encodeDays(request.daysOfWeek()),
                request.preferredTime(),
                request.timezone().trim());
        return toResponse(activityRepository.save(activity));
    }

    @Transactional(readOnly = true)
    public List<ActivityResponse> list(UUID tenantId, UUID userId) {
        return activityRepository.findAllByTenantIdAndUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                        tenantId, userId)
                .stream()
                .map(ActivityService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ActivityResponse get(UUID tenantId, UUID userId, String activityId) {
        return toResponse(findActivity(tenantId, userId, activityId));
    }

    @Transactional
    public ActivityResponse update(
            UUID tenantId, UUID userId, String activityId, UpdateActivityRequest request) {
        validateSchedule(request.frequency(), request.daysOfWeek(), request.timezone());
        ActivityEntity activity = findActivity(tenantId, userId, activityId);
        activity.update(
                request.name().trim(),
                normalizeDescription(request.description()),
                request.frequency(),
                encodeDays(request.daysOfWeek()),
                request.preferredTime(),
                request.timezone().trim());
        return toResponse(activity);
    }

    @Transactional
    public ActivityResponse updateSchedule(
            UUID tenantId, UUID userId, String activityId, UpdateScheduleRequest request) {
        validateSchedule(request.frequency(), request.daysOfWeek(), request.timezone());
        ActivityEntity activity = findActivity(tenantId, userId, activityId);
        activity.updateSchedule(
                request.frequency(),
                encodeDays(request.daysOfWeek()),
                request.preferredTime(),
                request.timezone().trim());
        return toResponse(activity);
    }

    @Transactional
    public void delete(UUID tenantId, UUID userId, String activityId) {
        findActivity(tenantId, userId, activityId).softDelete();
    }

    @Transactional
    public ActivityResponse complete(UUID tenantId, UUID userId, String activityId) {
        ActivityEntity activity = findActivity(tenantId, userId, activityId);
        activity.complete();
        return toResponse(activity);
    }

    public ActivityLogResult createLog(
            UUID tenantId,
            UUID userId,
            String activityId,
            CreateActivityLogRequest request,
            String idempotencyKey) {
        ActivityEntity activity = findActivity(tenantId, userId, activityId);
        return createLog(
                activity,
                userId,
                request.status(),
                request.loggedFor(),
                Instant.now(),
                request.source(),
                idempotencyKey);
    }

    public ActivityLogResult createDeviceLog(
            UUID tenantId,
            UUID userId,
            String activityId,
            ActivityLogStatus status,
            Instant occurredAt,
            String idempotencyKey) {
        ActivityEntity activity = findActivity(tenantId, userId, activityId);
        LocalDate loggedFor = occurredAt.atZone(ZoneId.of(activity.getTimezone())).toLocalDate();
        return createLog(
                activity,
                userId,
                status,
                loggedFor,
                occurredAt,
                ActivityLogSource.DEVICE,
                idempotencyKey);
    }

    private ActivityLogResult createLog(
            ActivityEntity activity,
            UUID userId,
            ActivityLogStatus status,
            LocalDate loggedFor,
            Instant occurredAt,
            ActivityLogSource source,
            String idempotencyKey) {
        UUID tenantId = activity.getTenantId();
        String key = validateIdempotencyKey(idempotencyKey);
        Optional<ActivityLogEntity> existing =
                activityLogRepository.findByTenantIdAndIdempotencyKey(tenantId, key);
        if (existing.isPresent()) {
            return existingLog(existing.get(), activity, userId);
        }

        try {
            ActivityLogResponse log = activityLogWriter.create(
                    tenantId,
                    userId,
                    activity.getId(),
                    status,
                    loggedFor,
                    occurredAt,
                    activity.getTimezone(),
                    source,
                    key);
            return new ActivityLogResult(log, true);
        } catch (DataIntegrityViolationException exception) {
            return activityLogRepository.findByTenantIdAndIdempotencyKey(tenantId, key)
                    .map(log -> existingLog(log, activity, userId))
                    .orElseThrow(() -> exception);
        }
    }

    @Transactional(readOnly = true)
    public List<ActivityLogResponse> listLogs(UUID tenantId, UUID userId, String activityId) {
        ActivityEntity activity = findActivity(tenantId, userId, activityId);
        return activityLogRepository
                .findAllByTenantIdAndActivityIdAndUserIdOrderByLoggedForDescCreatedAtDesc(
                        tenantId, activity.getId(), userId)
                .stream()
                .map(ActivityService::toResponse)
                .toList();
    }

    private ActivityLogResult existingLog(ActivityLogEntity log, ActivityEntity activity, UUID userId) {
        if (!log.getActivityId().equals(activity.getId()) || !log.getUserId().equals(userId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Idempotency-Key has already been used for another activity log.");
        }
        return new ActivityLogResult(toResponse(log), false);
    }

    private ActivityEntity findActivity(UUID tenantId, UUID userId, String activityId) {
        UUID id;
        try {
            id = UUID.fromString(activityId);
        } catch (IllegalArgumentException exception) {
            throw notFound();
        }
        return activityRepository.findByIdAndTenantIdAndUserIdAndDeletedAtIsNull(id, tenantId, userId)
                .orElseThrow(ActivityService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found.");
    }

    private void validateSchedule(ActivityFrequency frequency, List<Integer> daysOfWeek, String timezone) {
        if (daysOfWeek.stream().anyMatch(day -> day == null || day < 1 || day > 7)
                || daysOfWeek.stream().distinct().count() != daysOfWeek.size()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "daysOfWeek must contain unique ISO weekday numbers from 1 to 7.");
        }
        if (frequency != ActivityFrequency.DAILY && daysOfWeek.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Weekly and custom activities need at least one dayOfWeek.");
        }
        try {
            ZoneId.of(timezone.trim());
        } catch (DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Timezone must be a valid IANA timezone.");
        }
    }

    private static String validateIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.length() > 207) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Idempotency-Key must contain 1 to 207 non-whitespace characters.");
        }
        return key.trim();
    }

    private static String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.trim();
    }

    private static String encodeDays(List<Integer> daysOfWeek) {
        return daysOfWeek.stream().sorted().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static List<Integer> decodeDays(String daysOfWeek) {
        if (daysOfWeek.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(daysOfWeek.split(",")).map(Integer::parseInt).toList();
    }

    private static ActivityResponse toResponse(ActivityEntity activity) {
        return new ActivityResponse(
                activity.getId(),
                activity.getTenantId(),
                activity.getUserId(),
                activity.getName(),
                activity.getDescription(),
                activity.getFrequency(),
                decodeDays(activity.getDaysOfWeek()),
                activity.getPreferredTime(),
                activity.getTimezone(),
                activity.getStatus(),
                activity.getCreatedAt(),
                activity.getUpdatedAt());
    }

    static ActivityLogResponse toResponse(ActivityLogEntity log) {
        return new ActivityLogResponse(
                log.getId(),
                log.getTenantId(),
                log.getActivityId(),
                log.getUserId(),
                log.getStatus(),
                log.getLoggedFor(),
                log.getSource(),
                log.getIdempotencyKey(),
                log.getCreatedAt());
    }
}
