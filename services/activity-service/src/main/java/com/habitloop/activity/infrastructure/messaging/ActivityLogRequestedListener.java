package com.habitloop.activity.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.habitloop.activity.application.ActivityService;
import com.habitloop.activity.application.CreateActivityLogRequest;
import com.habitloop.activity.domain.ActivityLogSource;
import com.habitloop.activity.domain.ActivityLogStatus;
import java.io.IOException;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import io.awspring.cloud.sqs.annotation.SqsListener;

@Component
public class ActivityLogRequestedListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ActivityLogRequestedListener.class);

    private final ObjectMapper objectMapper;
    private final ActivityService activityService;

    public ActivityLogRequestedListener(ObjectMapper objectMapper, ActivityService activityService) {
        this.objectMapper = objectMapper;
        this.activityService = activityService;
    }

    @SqsListener("${habitloop.queues.activity-log-requests}")
    public void receive(String message) {
        ActivityLogRequest event;
        try {
            JsonNode detail = objectMapper.readTree(message).path("detail");
            if (detail.isTextual()) {
                detail = objectMapper.readTree(detail.textValue());
            }
            event = parseEvent(detail);
        } catch (IOException exception) {
            throw new IllegalArgumentException("ActivityLogRequested message must contain valid JSON.", exception);
        }

        try {
            activityService.createLog(
                    event.tenantId(),
                    event.userId(),
                    event.activityId().toString(),
                    new CreateActivityLogRequest(event.status(), event.loggedFor(), ActivityLogSource.DEVICE),
                    event.idempotencyKey());
        } catch (ResponseStatusException exception) {
            if (exception.getStatusCode() == HttpStatus.NOT_FOUND) {
                LOGGER.warn("Acknowledging device activity log for missing activityId={}", event.activityId());
                return;
            }
            throw exception;
        }
    }

    private static ActivityLogRequest parseEvent(JsonNode envelope) {
        if (!envelope.isObject()
                || !"ActivityLogRequested".equals(envelope.path("type").asText())
                || envelope.path("version").asInt(-1) != 1
                || !"habitloop.event-normalizer".equals(envelope.path("source").asText())) {
            throw new IllegalArgumentException("Expected an ActivityLogRequested event envelope.");
        }
        UUID tenantId = uuid(envelope.path("tenantId"), "tenantId");
        UUID userId = uuid(envelope.path("userId"), "userId");
        JsonNode payload = envelope.path("payload");
        UUID activityId = uuid(payload.path("activityId"), "activityId");
        ActivityLogStatus status = enumValue(payload.path("status"), ActivityLogStatus.class, "status");
        if (status != ActivityLogStatus.DONE) {
            throw new IllegalArgumentException("Device activity logs must have status DONE.");
        }
        if (!"DEVICE".equals(payload.path("source").asText())) {
            throw new IllegalArgumentException("ActivityLogRequested source must be DEVICE.");
        }
        String idempotencyKey = payload.path("idempotencyKey").asText();
        if (idempotencyKey.isBlank() || !idempotencyKey.startsWith("device:")) {
            throw new IllegalArgumentException("ActivityLogRequested needs a device idempotency key.");
        }
        LocalDate loggedFor;
        try {
            loggedFor = LocalDate.parse(payload.path("loggedFor").asText());
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("ActivityLogRequested loggedFor must be an ISO date.", exception);
        }
        return new ActivityLogRequest(tenantId, userId, activityId, status, loggedFor, idempotencyKey);
    }

    private static UUID uuid(JsonNode node, String field) {
        try {
            return UUID.fromString(requiredText(node, field));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(field + " must be a UUID.", exception);
        }
    }

    private static String requiredText(JsonNode node, String field) {
        if (!node.isTextual() || node.asText().isBlank()) {
            throw new IllegalArgumentException(field + " is required.");
        }
        return node.asText();
    }

    private static <T extends Enum<T>> T enumValue(JsonNode node, Class<T> enumType, String field) {
        try {
            return Enum.valueOf(enumType, requiredText(node, field));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(field + " is invalid.", exception);
        }
    }

    private record ActivityLogRequest(
            UUID tenantId,
            UUID userId,
            UUID activityId,
            ActivityLogStatus status,
            LocalDate loggedFor,
            String idempotencyKey) {}
}
