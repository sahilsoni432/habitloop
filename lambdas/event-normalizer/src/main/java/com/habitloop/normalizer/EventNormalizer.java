package com.habitloop.normalizer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequestEntry;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResponse;

public class EventNormalizer {

    private static final Logger LOGGER = Logger.getLogger(EventNormalizer.class.getName());
    private static final Set<String> PROVIDERS = Set.of("DEMO_WEARABLE", "FITBIT", "GARMIN", "PARTNER_APP");
    private static final String DEVICE_SOURCE = "habitloop.integration";
    private static final String OUTPUT_TYPE = "ActivityLogRequested";

    private final ObjectMapper objectMapper;
    private final EventBridgeClient eventBridgeClient;
    private final String eventBusName;
    private final java.util.function.Supplier<Instant> clock;

    public EventNormalizer(ObjectMapper objectMapper, EventBridgeClient eventBridgeClient, String eventBusName) {
        this(objectMapper, eventBridgeClient, eventBusName, Instant::now);
    }

    EventNormalizer(
            ObjectMapper objectMapper,
            EventBridgeClient eventBridgeClient,
            String eventBusName,
            java.util.function.Supplier<Instant> clock) {
        this.objectMapper = objectMapper;
        this.objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.eventBridgeClient = eventBridgeClient;
        this.eventBusName = eventBusName;
        this.clock = clock;
    }

    public void handle(JsonNode eventBridgeEvent) {
        try {
            if (eventBridgeEvent == null || !eventBridgeEvent.isObject()) {
                throw rejected("invalid EventBridge event");
            }
            if (!"DeviceEventReceived".equals(eventBridgeEvent.path("detail-type").asText())
                    || !DEVICE_SOURCE.equals(eventBridgeEvent.path("source").asText())) {
                throw rejected("unexpected EventBridge source or detail type");
            }
            JsonNode detail = eventBridgeEvent.path("detail");
            if (detail.isTextual()) {
                detail = objectMapper.readTree(detail.textValue());
            }
            NormalizedEvent normalized = normalize(detail);
            if (normalized == null) {
                return;
            }
            publish(normalized);
        } catch (RejectedEventException exception) {
            logRejection(exception.getMessage(), eventId(eventBridgeEvent));
        } catch (JsonProcessingException exception) {
            logRejection("detail is not valid JSON", eventId(eventBridgeEvent));
        }
    }

    private static String eventId(JsonNode eventBridgeEvent) {
        return eventBridgeEvent == null ? null : eventBridgeEvent.path("id").asText(null);
    }

    private NormalizedEvent normalize(JsonNode envelope) {
        if (!envelope.isObject() || !"DeviceEventReceived".equals(envelope.path("type").asText())) {
            throw rejected("unexpected event type");
        }
        if (envelope.path("version").asInt(-1) != 1
                || !DEVICE_SOURCE.equals(envelope.path("source").asText())) {
            throw rejected("unsupported event envelope");
        }

        uuid(envelope.path("eventId"), "eventId");
        UUID tenantId = uuid(envelope.path("tenantId"), "tenantId");
        UUID userId = uuid(envelope.path("userId"), "userId");
        Instant occurredAt = instant(envelope.path("occurredAt"), "occurredAt");
        JsonNode payload = envelope.path("payload");
        UUID activityId = uuid(payload.path("activityId"), "activityId");
        String provider = text(payload.path("provider"), "provider");
        String sourceEventId = text(payload.path("externalEventId"), "externalEventId");
        String eventType = text(payload.path("eventType"), "eventType");
        String valueUnit = text(payload.path("valueUnit"), "valueUnit");
        Instant payloadOccurredAt = instant(payload.path("occurredAt"), "payload.occurredAt");
        if (!occurredAt.equals(payloadOccurredAt)) {
            throw rejected("envelope and payload occurredAt values do not match");
        }

        if (!PROVIDERS.contains(provider)) {
            throw rejected("provider is not allowed");
        }
        if (!Set.of("WORKOUT_COMPLETED", "STEPS_GOAL_MET", "SLEEP_GOAL_MET").contains(eventType)) {
            throw rejected("eventType is not allowed");
        }
        if (!payload.path("value").canConvertToInt()) {
            throw rejected("value must be an integer");
        }
        int value = payload.path("value").intValue();
        String expectedUnit = "STEPS_GOAL_MET".equals(eventType) ? "STEPS" : "MINUTES";
        int minimum = "SLEEP_GOAL_MET".equals(eventType) ? 60 : 1;
        int maximum = switch (eventType) {
            case "WORKOUT_COMPLETED" -> 600;
            case "STEPS_GOAL_MET" -> 100_000;
            case "SLEEP_GOAL_MET" -> 1_080;
            default -> throw rejected("eventType is not allowed");
        };
        if (value < minimum || value > maximum || !expectedUnit.equals(valueUnit)) {
            throw rejected("value or valueUnit is outside the allowed range");
        }
        Instant now = clock.get();
        if (occurredAt.isBefore(now.minus(7, ChronoUnit.DAYS))
                || occurredAt.isAfter(now.plus(5, ChronoUnit.MINUTES))) {
            throw rejected("occurredAt is outside the accepted time window");
        }

        LocalDate loggedFor = occurredAt.atZone(java.time.ZoneOffset.UTC).toLocalDate();
        String idempotencyKey = "device:" + sourceEventId;
        UUID eventId = UUID.nameUUIDFromBytes((OUTPUT_TYPE + ":" + sourceEventId).getBytes(StandardCharsets.UTF_8));
        ActivityLogRequested payloadOut = new ActivityLogRequested(
                activityId,
                "DONE",
                loggedFor,
                "DEVICE",
                idempotencyKey,
                provider,
                eventType,
                value,
                valueUnit);
        EventEnvelope output = new EventEnvelope(
                eventId,
                OUTPUT_TYPE,
                1,
                tenantId,
                userId.toString(),
                occurredAt,
                "habitloop.event-normalizer",
                payloadOut);
        return new NormalizedEvent(output);
    }

    private void publish(NormalizedEvent normalized) {
        String detail;
        try {
            detail = objectMapper.writeValueAsString(normalized.envelope());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize ActivityLogRequested.", exception);
        }

        PutEventsResponse response = eventBridgeClient.putEvents(PutEventsRequest.builder()
                .entries(PutEventsRequestEntry.builder()
                        .eventBusName(eventBusName)
                        .source(normalized.envelope().source())
                        .detailType(normalized.envelope().type())
                        .time(normalized.envelope().occurredAt())
                        .detail(detail)
                        .build())
                .build());
        if (response.failedEntryCount() != null && response.failedEntryCount() > 0) {
            throw new IllegalStateException("EventBridge rejected ActivityLogRequested.");
        }
    }

    private void logRejection(String reason, String eventId) {
        try {
            LOGGER.warning(objectMapper.writeValueAsString(new Rejection("event_rejected", reason, eventId)));
        } catch (JsonProcessingException exception) {
            LOGGER.log(Level.WARNING, "event_rejected eventId={0} reason={1}", new Object[] {eventId, reason});
        }
    }

    private static UUID uuid(JsonNode node, String field) {
        String value = text(node, field);
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw rejected(field + " must be a UUID");
        }
    }

    private static Instant instant(JsonNode node, String field) {
        String value = text(node, field);
        try {
            return Instant.parse(value);
        } catch (RuntimeException exception) {
            throw rejected(field + " must be an ISO-8601 instant");
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isTextual() || node.textValue().isBlank()) {
            throw rejected(field + " is required");
        }
        String value = node.textValue();
        if ("externalEventId".equals(field) && value.length() > 200) {
            throw rejected("externalEventId exceeds 200 characters");
        }
        return value;
    }

    private static RejectedEventException rejected(String reason) {
        return new RejectedEventException(reason);
    }

    private record NormalizedEvent(EventEnvelope envelope) {}

    private record EventEnvelope(
            UUID eventId,
            String type,
            int version,
            UUID tenantId,
            String userId,
            Instant occurredAt,
            String source,
            ActivityLogRequested payload) {}

    private record ActivityLogRequested(
            UUID activityId,
            String status,
            LocalDate loggedFor,
            String source,
            String idempotencyKey,
            String provider,
            String eventType,
            int value,
            String valueUnit) {}

    private record Rejection(String event, String reason, String eventId) {}

    private static final class RejectedEventException extends RuntimeException {

        private RejectedEventException(String message) {
            super(message);
        }
    }
}
