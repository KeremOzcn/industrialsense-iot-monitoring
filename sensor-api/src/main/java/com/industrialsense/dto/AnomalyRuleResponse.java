package com.industrialsense.dto;

import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Severity;

public record AnomalyRuleResponse(
        Long id,
        Long sensorId,
        Double minThreshold,
        Double maxThreshold,
        Severity severity
) {
    public static AnomalyRuleResponse from(AnomalyRule rule) {
        return new AnomalyRuleResponse(
                rule.getId(),
                rule.getSensor().getId(),
                rule.getMinThreshold(),
                rule.getMaxThreshold(),
                rule.getSeverity()
        );
    }
}
