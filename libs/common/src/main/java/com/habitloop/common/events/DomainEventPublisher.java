package com.habitloop.common.events;

public interface DomainEventPublisher {

    void publish(EventEnvelope event);
}
