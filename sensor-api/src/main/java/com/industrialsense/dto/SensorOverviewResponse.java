package com.industrialsense.dto;

import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorReading;
import com.industrialsense.model.SensorType;

import java.time.Instant;

public record SensorOverviewResponse(
        Long id,
        String name,
        SensorType type,
        String location,
        String unit,
        Double latestValue,
        Instant latestTimestamp,
        Boolean isAnomaly
) {
    public static SensorOverviewResponse from(Sensor sensor, SensorReading latestReading) {
        return new SensorOverviewResponse(
                sensor.getId(),
                sensor.getName(),
                sensor.getType(),
                sensor.getLocation(),
                sensor.getUnit(),
                latestReading != null ? latestReading.getValue() : null,
                latestReading != null ? latestReading.getTimestamp() : null,
                latestReading != null ? latestReading.getIsAnomaly() : Boolean.FALSE
        );
    }
}
