package com.industrialsense.dto;

import com.industrialsense.model.AlertSource;
import com.industrialsense.model.AlertStatus;
import com.industrialsense.model.AnomalyAlert;
import com.industrialsense.model.Severity;

import java.time.Instant;

public record AnomalyAlertResponse(
        Long id,
        Long sensorId,
        String sensorName,
        Long sensorReadingId,
        Severity severity,
        AlertSource source,
        String recipientEmail,
        String subject,
        AlertStatus status,
        Instant createdAt
) {
    public static AnomalyAlertResponse from(AnomalyAlert alert) {
        return new AnomalyAlertResponse(
                alert.getId(),
                alert.getSensor().getId(),
                alert.getSensor().getName(),
                alert.getSensorReadingId(),
                alert.getSeverity(),
                alert.getSource(),
                alert.getRecipientEmail(),
                alert.getSubject(),
                alert.getStatus(),
                alert.getCreatedAt()
        );
    }
}
