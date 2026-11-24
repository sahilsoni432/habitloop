package com.habitloop.integration.application;

import com.habitloop.integration.infrastructure.persistence.RawDeviceEventEntity;
import com.habitloop.integration.infrastructure.persistence.RawDeviceEventRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RawDeviceEventPublicationMarker {

    private final RawDeviceEventRepository rawDeviceEventRepository;

    public RawDeviceEventPublicationMarker(RawDeviceEventRepository rawDeviceEventRepository) {
        this.rawDeviceEventRepository = rawDeviceEventRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markPublished(UUID eventId) {
        RawDeviceEventEntity event = rawDeviceEventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Device event disappeared before publication tracking."));
        event.markPublished(Instant.now());
    }
}
