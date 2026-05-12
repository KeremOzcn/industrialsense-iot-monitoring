package com.industrialsense.dto;

import com.industrialsense.model.SensorType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SensorRegistrationRequest(
        @NotBlank(message = "Sensor name is required")
        @Size(max = 100, message = "Sensor name must not exceed 100 characters")
        String name,

        @NotNull(message = "Sensor type is required")
        SensorType type,

        @NotBlank(message = "Location is required")
        @Size(max = 200, message = "Location must not exceed 200 characters")
        String location,

        @NotBlank(message = "Unit is required")
        @Pattern(regexp = "^[\\w°/%·\\-]+$", message = "Unit contains invalid characters")
        @Size(max = 20, message = "Unit must not exceed 20 characters")
        String unit
) {}
