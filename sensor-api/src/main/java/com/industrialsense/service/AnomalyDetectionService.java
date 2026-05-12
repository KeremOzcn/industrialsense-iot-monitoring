package com.industrialsense.service;

import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.SensorReading;
import com.industrialsense.repository.AnomalyRuleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnomalyDetectionService {

    private final AnomalyRuleRepository ruleRepository;

    public void evaluateReading(SensorReading reading) {
        if (reading == null || reading.getValue() == null || reading.getSensor() == null
                || reading.getSensor().getId() == null) {
            log.warn("Invalid reading provided for anomaly evaluation.");
            return;
        }

        List<AnomalyRule> rules = ruleRepository.findBySensorId(reading.getSensor().getId());

        if (rules.isEmpty()) {
            reading.setIsAnomaly(false);
            return;
        }

        double value = reading.getValue();
        boolean isAnomaly = false;

        for (AnomalyRule rule : rules) {
            if (value < rule.getMinThreshold() || value > rule.getMaxThreshold()) {
                isAnomaly = true;
                log.warn("ANOMALY DETECTED! Severity: {} | Sensor: {} | Value: {} | Allowed Range: [{} - {}]",
                        rule.getSeverity(),
                        reading.getSensor().getName(),
                        value,
                        rule.getMinThreshold(),
                        rule.getMaxThreshold());
                break; // first breached rule is sufficient; no need to evaluate further
            }
        }

        reading.setIsAnomaly(isAnomaly);
    }
}
