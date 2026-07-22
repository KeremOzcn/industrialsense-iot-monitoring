package com.industrialsense.service;

import com.industrialsense.dto.AnomalyRuleRequest;
import com.industrialsense.dto.AnomalyRuleResponse;
import com.industrialsense.dto.SensorRegistrationRequest;
import com.industrialsense.dto.SensorResponse;
import com.industrialsense.exception.ResourceNotFoundException;
import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorType;
import com.industrialsense.model.Severity;
import com.industrialsense.repository.AnomalyRuleRepository;
import com.industrialsense.repository.SensorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SensorServiceTest {

    @Mock
    private SensorRepository sensorRepository;

    @Mock
    private AnomalyRuleRepository ruleRepository;

    private SensorService sensorService;

    private Sensor sampleSensor;

    @BeforeEach
    void setUp() {
        sensorService = new SensorService(sensorRepository, ruleRepository);
        sampleSensor = Sensor.builder()
                .id(1L)
                .name("TEMP-01")
                .type(SensorType.TEMPERATURE)
                .location("Hall A")
                .unit("C")
                .createdAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("Register a new sensor when name is unique")
    void registerSensor_uniqueName_createsSensor() {
        SensorRegistrationRequest request = new SensorRegistrationRequest(
                "TEMP-01", SensorType.TEMPERATURE, "Hall A", "C");
        when(sensorRepository.existsByName("TEMP-01")).thenReturn(false);
        when(sensorRepository.save(any(Sensor.class))).thenReturn(sampleSensor);

        SensorResponse response = sensorService.registerSensor(request);

        assertThat(response.name()).isEqualTo("TEMP-01");
        assertThat(response.type()).isEqualTo(SensorType.TEMPERATURE);
        assertThat(response.location()).isEqualTo("Hall A");
        assertThat(response.unit()).isEqualTo("C");
    }

    @Test
    @DisplayName("Register sensor with duplicate name throws IllegalArgumentException")
    void registerSensor_duplicateName_throws() {
        SensorRegistrationRequest request = new SensorRegistrationRequest(
                "TEMP-01", SensorType.TEMPERATURE, "Hall A", "C");
        when(sensorRepository.existsByName("TEMP-01")).thenReturn(true);

        assertThatThrownBy(() -> sensorService.registerSensor(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    @DisplayName("Get all sensors returns a page of responses")
    void getAllSensors_returnsPage() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Sensor> page = new PageImpl<>(List.of(sampleSensor), pageable, 1);
        when(sensorRepository.findAll(pageable)).thenReturn(page);

        Page<SensorResponse> result = sensorService.getAllSensors(pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).name()).isEqualTo("TEMP-01");
    }

    @Test
    @DisplayName("Get sensor by ID returns the sensor when found")
    void getSensorById_found_returnsSensor() {
        when(sensorRepository.findById(1L)).thenReturn(Optional.of(sampleSensor));

        Sensor result = sensorService.getSensorById(1L);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getName()).isEqualTo("TEMP-01");
    }

    @Test
    @DisplayName("Get sensor by ID throws ResourceNotFoundException when missing")
    void getSensorById_missing_throws() {
        when(sensorRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sensorService.getSensorById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Sensor not found with id: 99");
    }

    @Test
    @DisplayName("Get rules for sensor returns mapped rule responses")
    void getRulesForSensor_returnsRules() {
        AnomalyRule rule = AnomalyRule.builder()
                .id(10L)
                .sensor(sampleSensor)
                .minThreshold(10.0)
                .maxThreshold(50.0)
                .severity(Severity.HIGH)
                .build();
        when(sensorRepository.findById(1L)).thenReturn(Optional.of(sampleSensor));
        when(ruleRepository.findBySensorId(1L)).thenReturn(List.of(rule));

        List<AnomalyRuleResponse> result = sensorService.getRulesForSensor(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).minThreshold()).isEqualTo(10.0);
        assertThat(result.get(0).severity()).isEqualTo(Severity.HIGH);
    }

    @Test
    @DisplayName("Create rule for existing sensor persists and returns the rule")
    void createRule_success() {
        AnomalyRuleRequest request = new AnomalyRuleRequest(10.0, 50.0, Severity.HIGH);
        AnomalyRule savedRule = AnomalyRule.builder()
                .id(10L)
                .sensor(sampleSensor)
                .minThreshold(10.0)
                .maxThreshold(50.0)
                .severity(Severity.HIGH)
                .build();
        when(sensorRepository.findById(1L)).thenReturn(Optional.of(sampleSensor));
        when(ruleRepository.save(any(AnomalyRule.class))).thenReturn(savedRule);

        AnomalyRuleResponse response = sensorService.createRule(1L, request);

        assertThat(response.sensorId()).isEqualTo(1L);
        assertThat(response.minThreshold()).isEqualTo(10.0);
        assertThat(response.maxThreshold()).isEqualTo(50.0);
        assertThat(response.severity()).isEqualTo(Severity.HIGH);
    }

    @Test
    @DisplayName("Delete rule succeeds when rule belongs to sensor")
    void deleteRule_matchingSensor_deletes() {
        AnomalyRule rule = AnomalyRule.builder()
                .id(10L)
                .sensor(sampleSensor)
                .minThreshold(10.0)
                .maxThreshold(50.0)
                .severity(Severity.HIGH)
                .build();
        when(ruleRepository.findById(10L)).thenReturn(Optional.of(rule));

        sensorService.deleteRule(1L, 10L);

        verify(ruleRepository).delete(rule);
    }

    @Test
    @DisplayName("Delete rule throws ResourceNotFoundException when rule belongs to another sensor")
    void deleteRule_mismatchedSensor_throws() {
        AnomalyRule rule = AnomalyRule.builder()
                .id(10L)
                .sensor(sampleSensor)
                .build();
        when(ruleRepository.findById(10L)).thenReturn(Optional.of(rule));

        assertThatThrownBy(() -> sensorService.deleteRule(2L, 10L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Rule not found with id: 10");
    }
}
