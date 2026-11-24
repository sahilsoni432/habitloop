package com.habitloop.integration.application;

import com.habitloop.integration.infrastructure.persistence.RawDeviceEventEntity;
import com.habitloop.integration.infrastructure.persistence.RawDeviceEventRepository;
import com.habitloop.integration.infrastructure.persistence.IntegrationConnectionRepository;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RawDeviceEventRelay {

    private static final Logger LOGGER = LoggerFactory.getLogger(RawDeviceEventRelay.class);

    private final RawDeviceEventRepository eventRepository;
    private final IntegrationConnectionRepository connectionRepository;
    private final DeviceEventReceivedPublisher eventPublisher;
    private final RawDeviceEventPublicationMarker publicationMarker;

    public RawDeviceEventRelay(
            RawDeviceEventRepository eventRepository,
            IntegrationConnectionRepository connectionRepository,
            DeviceEventReceivedPublisher eventPublisher,
            RawDeviceEventPublicationMarker publicationMarker) {
        this.eventRepository = eventRepository;
        this.connectionRepository = connectionRepository;
        this.eventPublisher = eventPublisher;
        this.publicationMarker = publicationMarker;
    }

    @Scheduled(fixedDelay = 30_000)
    public void relayUnpublishedEvents() {
        List<RawDeviceEventEntity> events = eventRepository
                .findTop100ByPublishedAtIsNullAndReceivedAtBeforeOrderByReceivedAtAsc(
                        Instant.now().minusSeconds(30));
        for (RawDeviceEventEntity rawEvent : events) {
            try {
                eventPublisher.publish(toEvent(rawEvent));
                publicationMarker.markPublished(rawEvent.getId());
            } catch (RuntimeException exception) {
                LOGGER.warn(
                        "Failed to relay DeviceEventReceived for eventId={} tenantId={}",
                        rawEvent.getId(),
                        rawEvent.getTenantId(),
                        exception);
            }
        }
    }

    private DeviceEventReceived toEvent(RawDeviceEventEntity rawEvent) {
        var connection = connectionRepository
                .findByIdAndTenantId(rawEvent.getConnectionId(), rawEvent.getTenantId())
                .orElseThrow(() -> new IllegalStateException("Device event connection disappeared before relay."));
        return new DeviceEventReceived(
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
                IntegrationService.valueUnit(rawEvent.getEventType()));
    }
}
