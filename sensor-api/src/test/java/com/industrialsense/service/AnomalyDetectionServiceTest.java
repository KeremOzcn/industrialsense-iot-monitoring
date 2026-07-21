package com.industrialsense.service;

import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorReading;
import com.industrialsense.model.SensorType;
import com.industrialsense.model.Severity;
import com.industrialsense.repository.AnomalyRuleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnomalyDetectionServiceTest {

    @Mock
    private AnomalyRuleRepository ruleRepository;

    private AnomalyDetectionService anomalyService;

    private Sensor testSensor;

    @BeforeEach
    void setUp() {
        anomalyService = new AnomalyDetectionService(ruleRepository);
        testSensor = Sensor.builder()
                .id(1L)
                .name("TEST-SENS")
                .type(SensorType.TEMPERATURE)
                .location("Zone A")
                .unit("C")
                .build();
    }

    private SensorReading createReading(Double value) {
        return SensorReading.builder()
                .sensor(testSensor)
                .value(value)
                .timestamp(Instant.now())
                .isAnomaly(false)
                .build();
    }

    private AnomalyRule createRule(Double min, Double max, Severity severity) {
        return AnomalyRule.builder()
                .id(100L)
                .sensor(testSensor)
                .minThreshold(min)
                .maxThreshold(max)
                .severity(severity)
                .build();
    }

    @Test
    @DisplayName("1. Normal reading (within bounds) should NOT be an anomaly")
    void normalReading_withinBounds() {
        SensorReading reading = createReading(50.0);
        when(ruleRepository.findBySensorId(1L)).thenReturn(List.of(createRule(20.0, 80.0, Severity.MEDIUM)));

        AnomalyRule result = anomalyService.evaluateReading(reading);

        assertFalse(reading.getIsAnomaly());
        assertNull(result);
        verify(ruleRepository).findBySensorId(1L);
    }

    @Test
    @DisplayName("2. Value exactly on minThreshold should NOT be an anomaly")
    void valueEqualsMinThreshold() {
        SensorReading reading = createReading(20.0);
        when(ruleRepository.findBySensorId(1L)).thenReturn(List.of(createRule(20.0, 80.0, Severity.MEDIUM)));

        anomalyService.evaluateReading(reading);

        assertFalse(reading.getIsAnomaly());
    }

    @Test
    @DisplayName("3. Value exactly on maxThreshold should NOT be an anomaly")
    void valueEqualsMaxThreshold() {
        SensorReading reading = createReading(80.0);
        when(ruleRepository.findBySensorId(1L)).thenReturn(List.of(createRule(20.0, 80.0, Severity.HIGH)));

        anomalyService.evaluateReading(reading);

        assertFalse(reading.getIsAnomaly());
    }

    @Test
    @DisplayName("4. Value strictly below minThreshold SHOULD be an anomaly")
    void valueStrictlyBelowMinThreshold() {
        SensorReading reading = createReading(19.9);
        AnomalyRule rule = createRule(20.0, 80.0, Severity.LOW);
        when(ruleRepository.findBySensorId(1L)).thenReturn(List.of(rule));

        AnomalyRule result = anomalyService.evaluateReading(reading);

        assertTrue(reading.getIsAnomaly());
        assertSame(rule, result);
    }

    @Test
    @DisplayName("5. Value strictly above maxThreshold SHOULD be an anomaly")
    void valueStrictlyAboveMaxThreshold() {
        SensorReading reading = createReading(80.1);
        AnomalyRule rule = createRule(20.0, 80.0, Severity.HIGH);
        when(ruleRepository.findBySensorId(1L)).thenReturn(List.of(rule));

        AnomalyRule result = anomalyService.evaluateReading(reading);

        assertTrue(reading.getIsAnomaly());
        assertSame(rule, result);
    }

    @Test
    @DisplayName("6. Multiple rules, one broken SHOULD be an anomaly")
    void multipleRules_oneBroken() {
        SensorReading reading = createReading(90.0);
        AnomalyRule broadRule = createRule(0.0, 100.0, Severity.LOW);
        AnomalyRule strictRule = createRule(20.0, 80.0, Severity.HIGH); // 90 breaks this one
        when(ruleRepository.findBySensorId(1L)).thenReturn(List.of(broadRule, strictRule));

        AnomalyRule result = anomalyService.evaluateReading(reading);

        assertTrue(reading.getIsAnomaly());
        assertSame(strictRule, result);
    }

    @Test
    @DisplayName("7. Multiple rules, none broken should NOT be an anomaly")
    void multipleRules_noneBroken() {
        SensorReading reading = createReading(50.0);
        AnomalyRule broadRule = createRule(0.0, 100.0, Severity.LOW);
        AnomalyRule strictRule = createRule(20.0, 80.0, Severity.HIGH);
        when(ruleRepository.findBySensorId(1L)).thenReturn(List.of(broadRule, strictRule));

        anomalyService.evaluateReading(reading);

        assertFalse(reading.getIsAnomaly());
    }

    @Test
    @DisplayName("8. No rules exist for sensor should NOT be an anomaly")
    void noRulesExist() {
        SensorReading reading = createReading(9999.9);
        when(ruleRepository.findBySensorId(1L)).thenReturn(Collections.emptyList());

        AnomalyRule result = anomalyService.evaluateReading(reading);

        assertFalse(reading.getIsAnomaly());
        assertNull(result);
    }

    @Test
    @DisplayName("9. Null reading provided should short-circuit safely")
    void nullReadingProvided() {
        AnomalyRule result = anomalyService.evaluateReading(null);

        assertNull(result);
        verifyNoInteractions(ruleRepository);
    }

    @Test
    @DisplayName("10. Null value in reading should short-circuit safely")
    void nullValueInReading() {
        SensorReading reading = createReading(null);
        AnomalyRule result = anomalyService.evaluateReading(reading);

        assertFalse(reading.getIsAnomaly());
        assertNull(result);
        verifyNoInteractions(ruleRepository);
    }
}
