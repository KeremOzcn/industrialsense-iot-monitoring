package com.industrialsense.dto;

import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorType;

import java.time.Instant;

public record SensorResponse(
        Long id,
        String name,
        SensorType type,
        String location,
        String unit,
        Instant createdAt
) {
    public static SensorResponse from(Sensor sensor) {
        return new SensorResponse(
                sensor.getId(),
                sensor.getName(),
                sensor.getType(),
                sensor.getLocation(),
                sensor.getUnit(),
                sensor.getCreatedAt()
        );
    }
}
