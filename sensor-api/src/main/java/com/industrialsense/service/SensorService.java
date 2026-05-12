package com.industrialsense.service;

import com.industrialsense.dto.AnomalyRuleRequest;
import com.industrialsense.dto.AnomalyRuleResponse;
import com.industrialsense.dto.SensorRegistrationRequest;
import com.industrialsense.dto.SensorResponse;
import com.industrialsense.exception.ResourceNotFoundException;
import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.repository.AnomalyRuleRepository;
import com.industrialsense.repository.SensorRepository;
import lombok.RequiredArgsConstructor;
import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SensorService {

    private final SensorRepository sensorRepository;
    private final AnomalyRuleRepository ruleRepository;

    @Transactional
    @CacheEvict(value = "sensors", allEntries = true)
    @SuppressWarnings("null") // JpaRepository.save() is @NonNull; IDE null-flow doesn't track it
    public SensorResponse registerSensor(SensorRegistrationRequest request) {
        if (sensorRepository.existsByName(request.name())) {
            throw new IllegalArgumentException("Sensor with name " + request.name() + " already exists");
        }
        Sensor sensor = Sensor.builder()
                .name(request.name())
                .type(request.type())
                .location(request.location())
                .unit(request.unit())
                .build();
        return SensorResponse.from(sensorRepository.save(sensor));
    }

    @Transactional(readOnly = true)
    public Page<SensorResponse> getAllSensors(@NonNull Pageable pageable) {
        return sensorRepository.findAll(pageable).map(SensorResponse::from);
    }

    @Transactional(readOnly = true)
    public Sensor getSensorById(Long id) {
        return sensorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sensor not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public List<AnomalyRuleResponse> getRulesForSensor(Long sensorId) {
        getSensorById(sensorId);
        return ruleRepository.findBySensorId(sensorId).stream()
                .map(AnomalyRuleResponse::from)
                .toList();
    }

    @Transactional
    @SuppressWarnings("null")
    public AnomalyRuleResponse createRule(Long sensorId, AnomalyRuleRequest request) {
        Sensor sensor = getSensorById(sensorId);
        AnomalyRule rule = AnomalyRule.builder()
                .sensor(sensor)
                .minThreshold(request.minThreshold())
                .maxThreshold(request.maxThreshold())
                .severity(request.severity())
                .build();
        return AnomalyRuleResponse.from(ruleRepository.save(rule));
    }

    @Transactional
    public void deleteRule(Long sensorId, Long ruleId) {
        AnomalyRule rule = ruleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException("Rule not found with id: " + ruleId));
        if (!rule.getSensor().getId().equals(sensorId)) {
            throw new ResourceNotFoundException("Rule not found with id: " + ruleId);
        }
        ruleRepository.delete(rule);
    }
}
