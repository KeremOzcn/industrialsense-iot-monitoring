package com.industrialsense.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record BulkReadingItem(
        @NotNull(message = "Sensor ID is required") Long sensorId,
        @NotNull(message = "Reading value is required") Double value,
        Instant timestamp  // null -> server assigns current time
) {}
