package com.habitloop.normalizer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResponse;

class EventNormalizerTest {

    private static final Instant NOW = Instant.parse("2026-11-25T02:00:00Z");
    private static final String SOURCE_EVENT_ID = "fitbit-event-17";
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final EventBridgeClient eventBridgeClient = org.mockito.Mockito.mock(EventBridgeClient.class);
    private EventNormalizer normalizer;

    @BeforeEach
    void setUp() {
        when(eventBridgeClient.putEvents(any(PutEventsRequest.class)))
                .thenReturn(PutEventsResponse.builder().failedEntryCount(0).build());
        normalizer = new EventNormalizer(objectMapper, eventBridgeClient, "habitloop-bus", () -> NOW);
    }

    @Test
    void normalizesValidDeviceEventAndPublishesRequestedLog() throws Exception {
        normalizer.handle(eventBridgeEvent(validEnvelope()));

        ArgumentCaptor<PutEventsRequest> requestCaptor = ArgumentCaptor.forClass(PutEventsRequest.class);
        verify(eventBridgeClient).putEvents(requestCaptor.capture());
        PutEventsRequest request = requestCaptor.getValue();
        assertThat(request.entries()).hasSize(1);
        assertThat(request.entries().get(0).detailType()).isEqualTo("ActivityLogRequested");

        JsonNode output = objectMapper.readTree(request.entries().get(0).detail());
        assertThat(output.path("source").asText()).isEqualTo("habitloop.event-normalizer");
        assertThat(output.path("eventId").asText()).isEqualTo(expectedOutputEventId().toString());
        JsonNode payload = output.path("payload");
        assertThat(payload.path("activityId").asText()).isEqualTo(activityId().toString());
        assertThat(payload.path("status").asText()).isEqualTo("DONE");
        assertThat(payload.path("loggedFor").asText()).isEqualTo("2026-11-25");
        assertThat(payload.path("source").asText()).isEqualTo("DEVICE");
        assertThat(payload.path("idempotencyKey").asText()).isEqualTo("device:" + SOURCE_EVENT_ID);
        assertThat(payload.path("provider").asText()).isEqualTo("FITBIT");
        assertThat(payload.path("eventType").asText()).isEqualTo("STEPS_GOAL_MET");
        assertThat(payload.path("value").asInt()).isEqualTo(10_000);
        assertThat(payload.path("valueUnit").asText()).isEqualTo("STEPS");
    }

    @Test
    void invalidDeviceEventIsRejectedWithoutPublishing() throws Exception {
        JsonNode envelope = validEnvelope();
        ((com.fasterxml.jackson.databind.node.ObjectNode) envelope.path("payload")).put("value", 0);

        normalizer.handle(eventBridgeEvent(envelope));

        verify(eventBridgeClient, never()).putEvents(any(PutEventsRequest.class));
    }

    @Test
    void repeatedSourceEventProducesSameDeterministicEventId() throws Exception {
        normalizer.handle(eventBridgeEvent(validEnvelope()));
        normalizer.handle(eventBridgeEvent(validEnvelope()));

        ArgumentCaptor<PutEventsRequest> requestCaptor = ArgumentCaptor.forClass(PutEventsRequest.class);
        verify(eventBridgeClient, org.mockito.Mockito.times(2)).putEvents(requestCaptor.capture());
        assertThat(requestCaptor.getAllValues())
                .extracting(request -> readEventId(request.entries().get(0).detail()))
                .containsOnly(expectedOutputEventId());
    }

    private JsonNode validEnvelope() throws Exception {
        return objectMapper.readTree("""
                {
                  "eventId": "%s",
                  "type": "DeviceEventReceived",
                  "version": 1,
                  "tenantId": "%s",
                  "userId": "%s",
                  "occurredAt": "2026-11-25T01:45:00Z",
                  "source": "habitloop.integration",
                  "payload": {
                    "activityId": "%s",
                    "provider": "FITBIT",
                    "externalEventId": "%s",
                    "eventType": "STEPS_GOAL_MET",
                    "occurredAt": "2026-11-25T01:45:00Z",
                    "value": 10000,
                    "valueUnit": "STEPS"
                  }
                }
                """
                .formatted(
                        UUID.randomUUID(),
                        tenantId(),
                        userId(),
                        activityId(),
                        SOURCE_EVENT_ID));
    }

    private JsonNode eventBridgeEvent(JsonNode detail) {
        com.fasterxml.jackson.databind.node.ObjectNode event = objectMapper.createObjectNode();
        event.put("id", UUID.randomUUID().toString());
        event.put("detail-type", "DeviceEventReceived");
        event.put("source", "habitloop.integration");
        event.set("detail", detail);
        return event;
    }

    private UUID readEventId(String detail) {
        try {
            return UUID.fromString(objectMapper.readTree(detail).path("eventId").asText());
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private static UUID expectedOutputEventId() {
        return UUID.nameUUIDFromBytes(("ActivityLogRequested:" + SOURCE_EVENT_ID).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static UUID tenantId() {
        return UUID.fromString("6a7d7585-7818-42eb-85be-30bc1be877e3");
    }

    private static UUID userId() {
        return UUID.fromString("8cae3ce2-1c53-4d08-924a-c6f8c4219681");
    }

    private static UUID activityId() {
        return UUID.fromString("ea6cbc27-f7d8-458c-bc73-88c926aa5f78");
    }
}
