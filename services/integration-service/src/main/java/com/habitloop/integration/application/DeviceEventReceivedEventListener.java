package com.habitloop.integration.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class DeviceEventReceivedEventListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(DeviceEventReceivedEventListener.class);

    private final DeviceEventReceivedPublisher eventPublisher;
    private final RawDeviceEventPublicationMarker publicationMarker;

    public DeviceEventReceivedEventListener(
            DeviceEventReceivedPublisher eventPublisher,
            RawDeviceEventPublicationMarker publicationMarker) {
        this.eventPublisher = eventPublisher;
        this.publicationMarker = publicationMarker;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishDeviceEvent(DeviceEventReceived event) {
        try {
            eventPublisher.publish(event);
            publicationMarker.markPublished(event.rawEventId());
        } catch (RuntimeException exception) {
            LOGGER.warn(
                    "Failed to publish DeviceEventReceived for eventId={} tenantId={}",
                    event.rawEventId(),
                    event.tenantId(),
                    exception);
        }
    }
}
