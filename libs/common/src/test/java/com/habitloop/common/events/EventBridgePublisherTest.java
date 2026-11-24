package com.habitloop.common.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResponse;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResultEntry;

class EventBridgePublisherTest {

    private final EventBridgeClient client = org.mockito.Mockito.mock(EventBridgeClient.class);
    private final EventBridgePublisher publisher =
            new EventBridgePublisher(client, new ObjectMapper().findAndRegisterModules(), "habitloop-bus");

    @Test
    void publishesEnvelopeAsEventBridgeDetail() {
        EventEnvelope event = sampleEvent();
        when(client.putEvents(org.mockito.ArgumentMatchers.any(PutEventsRequest.class)))
                .thenReturn(PutEventsResponse.builder().failedEntryCount(0).entries(List.of(
                        PutEventsResultEntry.builder().eventId("published-id").build())).build());

        publisher.publish(event);

        ArgumentCaptor<PutEventsRequest> requestCaptor = ArgumentCaptor.forClass(PutEventsRequest.class);
        verify(client).putEvents(requestCaptor.capture());
        var entry = requestCaptor.getValue().entries().getFirst();
        assertThat(entry.eventBusName()).isEqualTo("habitloop-bus");
        assertThat(entry.source()).isEqualTo("habitloop.activity");
        assertThat(entry.detailType()).isEqualTo("ActivityLogged");
        assertThat(entry.detail()).contains(event.eventId().toString(), "tenantId");
    }

    @Test
    void reportsEventBridgeEntryFailures() {
        when(client.putEvents(org.mockito.ArgumentMatchers.any(PutEventsRequest.class)))
                .thenReturn(PutEventsResponse.builder()
                        .failedEntryCount(1)
                        .entries(List.of(PutEventsResultEntry.builder()
                                .errorCode("InternalFailure")
                                .errorMessage("retry later")
                                .build()))
                        .build());

        assertThatThrownBy(() -> publisher.publish(sampleEvent()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("InternalFailure");
    }

    private EventEnvelope sampleEvent() {
        return new EventEnvelope(
                UUID.randomUUID(),
                "ActivityLogged",
                1,
                UUID.randomUUID(),
                UUID.randomUUID().toString(),
                Instant.parse("2026-01-01T00:00:00Z"),
                "habitloop.activity",
                java.util.Map.of("activityId", "act_123"));
    }
}
