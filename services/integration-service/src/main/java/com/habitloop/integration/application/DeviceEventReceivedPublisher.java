package com.habitloop.integration.application;

import com.habitloop.common.events.DomainEventPublisher;
import com.habitloop.common.events.EventEnvelope;
import org.springframework.stereotype.Component;

@Component
public class DeviceEventReceivedPublisher {

    private final DomainEventPublisher domainEventPublisher;

    public DeviceEventReceivedPublisher(DomainEventPublisher domainEventPublisher) {
        this.domainEventPublisher = domainEventPublisher;
    }

    public void publish(DeviceEventReceived event) {
        DeviceEventReceivedPayload payload = new DeviceEventReceivedPayload(
                event.connectionId(),
                event.activityId(),
                event.provider(),
                event.externalEventId(),
                event.eventType(),
                event.occurredAt(),
                event.value(),
                event.valueUnit());
        domainEventPublisher.publish(new EventEnvelope(
                event.rawEventId(),
                "DeviceEventReceived",
                1,
                event.tenantId(),
                event.userId().toString(),
                event.occurredAt(),
                "habitloop.integration",
                payload));
    }
}
