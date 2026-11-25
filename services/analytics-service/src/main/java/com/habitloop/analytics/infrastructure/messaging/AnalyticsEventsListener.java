package com.habitloop.analytics.infrastructure.messaging;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.habitloop.analytics.application.AnalyticsEventProcessor;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.springframework.stereotype.Component;

@Component
public class AnalyticsEventsListener {

    private final ObjectMapper objectMapper;
    private final AnalyticsEventProcessor processor;

    public AnalyticsEventsListener(ObjectMapper objectMapper, AnalyticsEventProcessor processor) {
        this.objectMapper = objectMapper;
        this.processor = processor;
    }

    @SqsListener("${habitloop.queues.analytics-events}")
    public void receive(String message) {
        JsonNode detail;
        String detailType;
        try {
            JsonNode event = objectMapper.readTree(message);
            detailType = requiredText(event.path("detail-type"), "detail-type");
            detail = event.path("detail");
            if (detail.isTextual()) {
                detail = objectMapper.readTree(detail.textValue());
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException("Analytics SQS message must contain valid JSON.", exception);
        }

        if (!detail.isObject()
                || !detailType.equals(requiredText(detail.path("type"), "type"))
                || detail.path("version").asInt(-1) != 1) {
            throw new IllegalArgumentException("Analytics message detail-type and version must match its envelope.");
        }
        UUID eventId = uuid(detail.path("eventId"), "eventId");
        UUID tenantId = uuid(detail.path("tenantId"), "tenantId");
        UUID userId = uuid(detail.path("userId"), "userId");
        Instant occurredAt = instant(detail.path("occurredAt"), "occurredAt");
        String source = requiredText(detail.path("source"), "source");
        JsonNode payload = detail.path("payload");
        switch (detailType) {
            case "ActivityLogged" -> {
                if (!"habitloop.activity".equals(source)) {
                    throw new IllegalArgumentException("ActivityLogged source must be habitloop.activity.");
                }
                String status = requiredText(payload.path("status"), "status");
                if (!"DONE".equals(status) && !"MISSED".equals(status)) {
                    throw new IllegalArgumentException("ActivityLogged status must be DONE or MISSED.");
                }
                processor.activityLogged(
                        eventId,
                        tenantId,
                        userId,
                        uuid(payload.path("activityId"), "activityId"),
                        status,
                        localDate(payload.path("loggedFor"), "loggedFor"),
                        instant(payload.path("occurredAt"), "payload.occurredAt"),
                        requiredText(payload.path("timezone"), "timezone"));
            }
            case "ChallengeJoined", "ChallengeLeft" -> {
                if (!"habitloop.challenge".equals(source)) {
                    throw new IllegalArgumentException(detailType + " source must be habitloop.challenge.");
                }
                processor.challengeChanged(
                        eventId,
                        tenantId,
                        userId,
                        uuid(payload.path("challengeId"), "challengeId"),
                        uuid(payload.path("activityId"), "activityId"),
                        occurredAt,
                        "ChallengeJoined".equals(detailType));
            }
            default -> throw new IllegalArgumentException("Unsupported analytics event type: " + detailType);
        }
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

    private static Instant instant(JsonNode node, String field) {
        try {
            return Instant.parse(requiredText(node, field));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException(field + " must be an ISO instant.", exception);
        }
    }

    private static LocalDate localDate(JsonNode node, String field) {
        try {
            return LocalDate.parse(requiredText(node, field));
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException(field + " must be an ISO date.", exception);
        }
    }
}
