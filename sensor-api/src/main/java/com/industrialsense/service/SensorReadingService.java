package com.industrialsense.service;

import com.industrialsense.dto.ReadingSubmissionRequest;
import com.industrialsense.dto.SensorReadingResponse;
import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorReading;
import com.industrialsense.repository.SensorReadingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class SensorReadingService {

    private final SensorReadingRepository readingRepository;
    private final SensorService sensorService;
    private final AnomalyDetectionService anomalyDetectionService;
    private final AIPredictionService aiPredictionService;
    private final EmailAlertService emailAlertService;

    @Transactional
    @SuppressWarnings("null") // Spring Data save() @NonNull generic not resolved by IDE null checker
    public SensorReadingResponse submitReading(Long sensorId, ReadingSubmissionRequest request) {
        Sensor sensor = sensorService.getSensorById(sensorId);

        SensorReading reading = SensorReading.builder()
                .sensor(sensor)
                .value(request.value())
                .timestamp(request.timestamp() != null ? request.timestamp() : Instant.now())
                .isAnomaly(false)
                .build();

        AnomalyRule breachedRule = anomalyDetectionService.evaluateReading(reading);
        SensorReadingResponse response = SensorReadingResponse.from(
                Objects.requireNonNull(readingRepository.save(reading)));

        if (breachedRule != null) {
            // Guarded: the alert executor rejecting a task (e.g. saturated under a real
            // incident) must never roll back the reading write that just succeeded above.
            try {
                emailAlertService.sendRuleBasedAlertAsync(sensorId, reading.getId(), reading.getValue(),
                        breachedRule.getMinThreshold(), breachedRule.getMaxThreshold(),
                        breachedRule.getSeverity(), reading.getTimestamp());
            } catch (RuntimeException ex) {
                log.error("Failed to dispatch anomaly alert for sensor {}: {}", sensorId, ex.getMessage());
            }
        }
        aiPredictionService.predictFutureAnomalyAsync(sensorId);

        return response;
    }

    @Transactional(readOnly = true)
    public Page<SensorReadingResponse> getReadings(Long sensorId, Boolean anomalyOnly, Pageable pageable) {
        sensorService.getSensorById(sensorId);
        if (Boolean.TRUE.equals(anomalyOnly)) {
            return readingRepository
                    .findBySensorIdAndIsAnomalyOrderByTimestampDesc(sensorId, true, pageable)
                    .map(SensorReadingResponse::from);
        }
        return readingRepository
                .findBySensorIdOrderByTimestampDesc(sensorId, pageable)
                .map(SensorReadingResponse::from);
    }

    @Transactional(readOnly = true)
    public Page<SensorReadingResponse> getAllAnomalies(Pageable pageable) {
        return readingRepository
                .findByIsAnomalyTrueOrderByTimestampDesc(pageable)
                .map(SensorReadingResponse::from);
    }
}
