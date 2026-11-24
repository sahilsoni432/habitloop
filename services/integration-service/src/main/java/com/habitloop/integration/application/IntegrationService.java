package com.habitloop.integration.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.habitloop.integration.domain.DeviceEventType;
import com.habitloop.integration.domain.DeviceEventValueUnit;
import com.habitloop.integration.infrastructure.persistence.IntegrationConnectionEntity;
import com.habitloop.integration.infrastructure.persistence.IntegrationConnectionRepository;
import com.habitloop.integration.infrastructure.persistence.RawDeviceEventEntity;
import com.habitloop.integration.infrastructure.persistence.RawDeviceEventRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class IntegrationService {

    private static final int MAX_EVENT_BODY_BYTES = 8 * 1024;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final IntegrationConnectionRepository connectionRepository;
    private final RawDeviceEventRepository eventRepository;
    private final ActivityOwnershipVerifier activityOwnershipVerifier;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    public IntegrationService(
            IntegrationConnectionRepository connectionRepository,
            RawDeviceEventRepository eventRepository,
            ActivityOwnershipVerifier activityOwnershipVerifier,
            ApplicationEventPublisher applicationEventPublisher,
            ObjectMapper objectMapper,
            Validator validator) {
        this.connectionRepository = connectionRepository;
        this.eventRepository = eventRepository;
        this.activityOwnershipVerifier = activityOwnershipVerifier;
        this.applicationEventPublisher = applicationEventPublisher;
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    @Transactional
    public CreatedConnectionResponse createConnection(
            UUID tenantId, UUID userId, CreateConnectionRequest request, String accessToken) {
        activityOwnershipVerifier.verifyOwnership(request.activityId().toString(), accessToken);
        byte[] keyBytes = new byte[32];
        SECURE_RANDOM.nextBytes(keyBytes);
        String ingestKey = Base64.getUrlEncoder().withoutPadding().encodeToString(keyBytes);
        IntegrationConnectionEntity connection = connectionRepository.saveAndFlush(new IntegrationConnectionEntity(
                tenantId,
                userId,
                request.provider(),
                request.activityId(),
                sha256(ingestKey.getBytes(StandardCharsets.UTF_8))));
        return new CreatedConnectionResponse(toConnectionResponse(connection), ingestKey);
    }

    @Transactional(readOnly = true)
    public List<ConnectionResponse> listConnections(UUID tenantId, UUID userId) {
        return connectionRepository.findAllByTenantIdAndUserIdOrderByCreatedAtDesc(tenantId, userId).stream()
                .map(IntegrationService::toConnectionResponse)
                .toList();
    }

    @Transactional
    public void revokeConnection(UUID tenantId, UUID userId, UUID connectionId) {
        IntegrationConnectionEntity connection = connectionRepository
                .findByIdAndTenantIdAndUserIdAndRevokedAtIsNull(connectionId, tenantId, userId)
                .orElseThrow(IntegrationService::connectionNotFound);
        connection.revoke(Instant.now());
    }

    @Transactional
    public IngestionResult createDemoEvent(UUID tenantId, UUID userId, UUID connectionId) {
        IntegrationConnectionEntity connection = connectionRepository
                .findByIdAndTenantIdAndUserIdAndRevokedAtIsNull(connectionId, tenantId, userId)
                .orElseThrow(IntegrationService::connectionNotFound);
        DeviceEventRequest request =
                new DeviceEventRequest("demo-" + UUID.randomUUID(), DeviceEventType.WORKOUT_COMPLETED, Instant.now(), 30);
        return persistEvent(connection, request);
    }

    @Transactional
    public IngestionResult ingest(UUID connectionId, String ingestKey, byte[] rawBody) {
        IntegrationConnectionEntity connection = connectionRepository.findById(connectionId)
                .orElseThrow(IntegrationService::invalidIngestKey);
        if (connection.getRevokedAt() != null
                || ingestKey == null
                || !MessageDigest.isEqual(
                        connection.getIngestKeyHash(), sha256(ingestKey.getBytes(StandardCharsets.UTF_8)))) {
            throw invalidIngestKey();
        }
        DeviceEventRequest request = parseAndValidate(rawBody);
        return persistEvent(connection, request);
    }

    private DeviceEventRequest parseAndValidate(byte[] rawBody) {
        if (rawBody.length > MAX_EVENT_BODY_BYTES) {
            throw badRequest("Event body must be no larger than 8 KB.");
        }
        JsonNode body;
        try {
            body = objectMapper.readTree(rawBody);
        } catch (IOException exception) {
            throw badRequest("Event body must be valid JSON with externalEventId, eventType, occurredAt, and value.");
        }
        if (body == null || !body.isObject()) {
            throw badRequest("Event body must be a JSON object.");
        }
        Set<String> allowedFields = Set.of("externalEventId", "eventType", "occurredAt", "value");
        Iterator<String> fieldNames = body.fieldNames();
        while (fieldNames.hasNext()) {
            String fieldName = fieldNames.next();
            if (!allowedFields.contains(fieldName)) {
                throw badRequest("Unsupported event field: " + fieldName + ".");
            }
        }
        DeviceEventType bodyEventType = readEventType(body.get("eventType"));
        if (body.has("value") && !body.get("value").isNull()) {
            JsonNode valueNode = body.get("value");
            if (!valueNode.isIntegralNumber()) {
                if (bodyEventType != null) {
                    validateValue(bodyEventType, null);
                }
                throw badRequest("value must be an integer.");
            }
            if (!valueNode.canConvertToInt() && bodyEventType != null) {
                throw badRequest(valueRangeMessage(bodyEventType));
            }
        }
        if (body.has("externalEventId") && !body.get("externalEventId").isTextual()) {
            throw badRequest("externalEventId must be a string.");
        }
        if (body.has("eventType") && !body.get("eventType").isTextual()) {
            throw badRequest("eventType must be a string.");
        }
        if (body.has("occurredAt") && !body.get("occurredAt").isTextual()) {
            throw badRequest("occurredAt must be an ISO-8601 timestamp.");
        }
        DeviceEventRequest request;
        try {
            request = objectMapper.readValue(rawBody, DeviceEventRequest.class);
        } catch (IOException exception) {
            throw badRequest("Event body must be valid JSON with externalEventId, eventType, occurredAt, and value.");
        }
        if (request == null) {
            throw badRequest("Event body must be a JSON object.");
        }
        Set<ConstraintViolation<DeviceEventRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .sorted(Comparator.comparing(violation -> violation.getPropertyPath().toString()))
                    .map(ConstraintViolation::getMessage)
                    .findFirst()
                    .orElse("Invalid device event.");
            throw badRequest(message);
        }
        validateValue(request.eventType(), request.value());
        Instant now = Instant.now();
        if (request.occurredAt().isBefore(now.minus(7, ChronoUnit.DAYS))
                || request.occurredAt().isAfter(now.plus(5, ChronoUnit.MINUTES))) {
            throw badRequest("occurredAt must be within the past 7 days and no more than 5 minutes in the future.");
        }
        return request;
    }

    private static DeviceEventType readEventType(JsonNode eventTypeNode) {
        if (eventTypeNode == null || !eventTypeNode.isTextual()) {
            return null;
        }
        try {
            return DeviceEventType.valueOf(eventTypeNode.asText());
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private IngestionResult persistEvent(IntegrationConnectionEntity connection, DeviceEventRequest request) {
        validateValue(request.eventType(), request.value());
        String payload;
        try {
            payload = objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Validated device event could not be serialized.", exception);
        }
        UUID rawEventId = UUID.randomUUID();
        int inserted = eventRepository.insertIfAbsent(
                rawEventId,
                connection.getTenantId(),
                connection.getUserId(),
                connection.getId(),
                connection.getProvider().name(),
                request.externalEventId(),
                request.eventType().name(),
                request.occurredAt(),
                request.value(),
                payload);
        RawDeviceEventEntity rawEvent = eventRepository
                .findByTenantIdAndSourceAndExternalEventId(
                        connection.getTenantId(), connection.getProvider(), request.externalEventId())
                .orElseThrow(() -> new IllegalStateException("Device event was not persisted."));
        boolean created = inserted == 1;
        if (created) {
            applicationEventPublisher.publishEvent(new DeviceEventReceived(
                    rawEvent.getTenantId(),
                    rawEvent.getUserId(),
                    rawEvent.getConnectionId(),
                    connection.getActivityId(),
                    rawEvent.getId(),
                    rawEvent.getSource(),
                    rawEvent.getExternalEventId(),
                    rawEvent.getEventType(),
                    rawEvent.getOccurredAt(),
                    rawEvent.getValue(),
                    valueUnit(rawEvent.getEventType())));
        }
        return new IngestionResult(toDeviceEventResponse(rawEvent), created);
    }

    private static void validateValue(DeviceEventType eventType, Integer value) {
        if (eventType == null) {
            throw badRequest("eventType is required.");
        }
        boolean withinRange = switch (eventType) {
            case WORKOUT_COMPLETED -> value != null && value >= 1 && value <= 600;
            case STEPS_GOAL_MET -> value != null && value >= 1 && value <= 100_000;
            case SLEEP_GOAL_MET -> value != null && value >= 60 && value <= 1_080;
        };
        if (!withinRange) {
            throw badRequest(valueRangeMessage(eventType));
        }
    }

    private static String valueRangeMessage(DeviceEventType eventType) {
        return switch (eventType) {
            case WORKOUT_COMPLETED -> "value must be 1–600 minutes for WORKOUT_COMPLETED.";
            case STEPS_GOAL_MET -> "value must be 1–100000 steps for STEPS_GOAL_MET.";
            case SLEEP_GOAL_MET -> "value must be 60–1080 minutes for SLEEP_GOAL_MET.";
        };
    }

    static DeviceEventValueUnit valueUnit(DeviceEventType eventType) {
        return eventType == DeviceEventType.STEPS_GOAL_MET
                ? DeviceEventValueUnit.STEPS
                : DeviceEventValueUnit.MINUTES;
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private static ConnectionResponse toConnectionResponse(IntegrationConnectionEntity connection) {
        return new ConnectionResponse(
                connection.getId(),
                connection.getProvider(),
                connection.getActivityId(),
                connection.getCreatedAt(),
                connection.getRevokedAt());
    }

    private static DeviceEventResponse toDeviceEventResponse(RawDeviceEventEntity event) {
        return new DeviceEventResponse(
                event.getId(),
                event.getConnectionId(),
                event.getExternalEventId(),
                event.getEventType(),
                event.getOccurredAt(),
                event.getValue(),
                valueUnit(event.getEventType()),
                event.getReceivedAt());
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException connectionNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Integration connection not found.");
    }

    private static ResponseStatusException invalidIngestKey() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid ingest key or connection.");
    }
}
