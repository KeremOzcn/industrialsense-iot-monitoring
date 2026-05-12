package com.industrialsense.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.industrialsense.model.SensorReading;

import java.time.Instant;

public record SensorReadingResponse(
        Long id,
        Long sensorId,
        String sensorName,
        Double value,
        Instant timestamp,
        @JsonProperty("isAnomaly") Boolean isAnomaly
) {
    public static SensorReadingResponse from(SensorReading reading) {
        return new SensorReadingResponse(
                reading.getId(),
                reading.getSensor().getId(),
                reading.getSensor().getName(),
                reading.getValue(),
                reading.getTimestamp(),
                reading.getIsAnomaly()
        );
    }
}
