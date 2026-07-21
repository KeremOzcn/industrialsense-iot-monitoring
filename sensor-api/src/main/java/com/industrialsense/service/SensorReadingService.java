package com.industrialsense.service;

import com.industrialsense.dto.BulkReadingItem;
import com.industrialsense.dto.ReadingSubmissionRequest;
import com.industrialsense.dto.SensorOverviewResponse;
import com.industrialsense.dto.SensorReadingResponse;
import com.industrialsense.exception.ResourceNotFoundException;
import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorReading;
import com.industrialsense.repository.SensorReadingRepository;
import com.industrialsense.repository.SensorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class SensorReadingService {

    private final SensorReadingRepository readingRepository;
    private final SensorRepository sensorRepository;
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

    /**
     * Submits multiple sensor readings in a single request/transaction — used by
     * high-frequency clients (e.g. the sensor simulator) so N sensors cost one
     * HTTP call instead of N, keeping well under the per-client rate limit.
     * A single unknown sensor ID is skipped (logged) rather than failing the
     * whole batch.
     *
     * @param items the readings to submit
     * @return the successfully recorded readings, in submission order
     */
    @Transactional
    public List<SensorReadingResponse> submitBulkReadings(List<BulkReadingItem> items) {
        List<SensorReadingResponse> responses = new ArrayList<>();
        for (BulkReadingItem item : items) {
            try {
                responses.add(submitReading(item.sensorId(),
                        new ReadingSubmissionRequest(item.value(), item.timestamp())));
            } catch (ResourceNotFoundException ex) {
                log.warn("Skipping bulk reading for unknown sensor {}: {}", item.sensorId(), ex.getMessage());
            }
        }
        return responses;
    }

    /**
     * Returns every sensor paired with its latest reading, for dashboard/monitoring
     * clients — one call instead of one per sensor.
     */
    @Transactional(readOnly = true)
    public List<SensorOverviewResponse> getSensorsOverview() {
        return sensorRepository.findAll().stream()
                .map(sensor -> SensorOverviewResponse.from(sensor,
                        readingRepository.findTopBySensorIdOrderByTimestampDesc(sensor.getId()).orElse(null)))
                .toList();
    }
}
