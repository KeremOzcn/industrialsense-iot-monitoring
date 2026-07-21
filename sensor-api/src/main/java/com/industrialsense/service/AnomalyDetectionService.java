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

    /**
     * Evaluates a reading against its sensor's active rules, flags it as an
     * anomaly if any threshold is breached, and returns the breached rule so
     * callers can raise an alert with severity/threshold context.
     *
     * @param reading the reading to evaluate; its {@code isAnomaly} flag is mutated in place
     * @return the first breached {@link AnomalyRule}, or {@code null} if the reading is not anomalous
     */
    public AnomalyRule evaluateReading(SensorReading reading) {
        if (reading == null || reading.getValue() == null || reading.getSensor() == null
                || reading.getSensor().getId() == null) {
            log.warn("Invalid reading provided for anomaly evaluation.");
            return null;
        }

        List<AnomalyRule> rules = ruleRepository.findBySensorId(reading.getSensor().getId());

        if (rules.isEmpty()) {
            reading.setIsAnomaly(false);
            return null;
        }

        double value = reading.getValue();
        AnomalyRule breachedRule = null;

        for (AnomalyRule rule : rules) {
            if (value < rule.getMinThreshold() || value > rule.getMaxThreshold()) {
                breachedRule = rule;
                log.warn("ANOMALY DETECTED! Severity: {} | Sensor: {} | Value: {} | Allowed Range: [{} - {}]",
                        rule.getSeverity(),
                        reading.getSensor().getName(),
                        value,
                        rule.getMinThreshold(),
                        rule.getMaxThreshold());
                break; // first breached rule is sufficient; no need to evaluate further
            }
        }

        reading.setIsAnomaly(breachedRule != null);
        return breachedRule;
    }
}
