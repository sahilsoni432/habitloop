package com.habitloop.common.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;

import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequestEntry;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResponse;

public class EventBridgePublisher implements DomainEventPublisher {

    private final EventBridgeClient eventBridgeClient;
    private final ObjectMapper objectMapper;
    private final String busName;

    public EventBridgePublisher(
            EventBridgeClient eventBridgeClient,
            ObjectMapper objectMapper,
            String busName) {
        this.eventBridgeClient = eventBridgeClient;
        this.objectMapper = objectMapper;
        this.busName = busName;
    }

    @Override
    public void publish(EventEnvelope event) {
        String detail;
        try {
            detail = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("The event could not be serialized.", exception);
        }

        PutEventsRequestEntry entry = PutEventsRequestEntry.builder()
                .eventBusName(busName)
                .source(event.source())
                .detailType(event.type())
                .time(event.occurredAt())
                .detail(detail)
                .build();
        PutEventsResponse response = eventBridgeClient.putEvents(
                PutEventsRequest.builder().entries(entry).build());

        if (response.failedEntryCount() != null && response.failedEntryCount() > 0) {
            String error = response.entries().stream()
                    .filter(result -> result.errorCode() != null)
                    .map(result -> result.errorCode() + ": " + result.errorMessage())
                    .findFirst()
                    .orElse("EventBridge rejected the event.");
            throw new IllegalStateException("Failed to publish domain event: " + error);
        }
    }
}
