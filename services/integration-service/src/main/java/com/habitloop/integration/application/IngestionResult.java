package com.habitloop.integration.application;

public record IngestionResult(DeviceEventResponse event, boolean created) {
}
