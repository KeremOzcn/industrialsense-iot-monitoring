package com.industrialsense.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.industrialsense.model.SensorReading;
import com.industrialsense.repository.SensorReadingRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Communicates asynchronously with the Python FastAPI microservice
 * to predict upcoming statistical anomalies.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AIPredictionService {

    private final WebClient predictorWebClient;
    private final SensorReadingRepository readingRepository;
    private final EmailAlertService emailAlertService;

    /**
     * Sends the last 20 readings of a sensor to the Python AI microservice.
     * Executed asynchronously (non-blocking) using Project Reactor.
     *
     * @param sensorId the ID of the sensor that just received a reading
     */
    public void predictFutureAnomalyAsync(Long sensorId) {
        List<SensorReading> recentReadings = readingRepository.findTop20BySensorIdOrderByTimestampDesc(sensorId);

        if (recentReadings.size() < 5) {
            return;
        }

        // Python expects chronological order (oldest first)
        List<Double> chronological = new ArrayList<>(recentReadings.stream()
                .map(SensorReading::getValue)
                .toList());
        Collections.reverse(chronological);

        predictorWebClient.post()
                .uri("/predict")
                .bodyValue(new PredictionRequest(sensorId, chronological))
                .retrieve()
                .bodyToMono(PredictionResponse.class)
                .subscribe(
                        response -> {
                            if (response.isAnomalyPredicted()) {
                                log.warn("[AI PREDICTOR] Statistical Trend Anomaly Detected! Sensor: {}, Z-Score: {}",
                                        sensorId, response.getZScore());
                                double latestValue = chronological.get(chronological.size() - 1);
                                // Guarded: an exception thrown from this onNext callback (e.g. the
                                // alert executor rejecting the task) would otherwise propagate into
                                // Reactor's signal handling on the WebClient's event-loop thread.
                                try {
                                    emailAlertService.sendAiPredictedAlertAsync(sensorId, latestValue,
                                            response.getZScore());
                                } catch (RuntimeException ex) {
                                    log.error("Failed to dispatch AI-predicted alert for sensor {}: {}",
                                            sensorId, ex.getMessage());
                                }
                            }
                        },
                        error -> log.debug("AI predictor unavailable: {}", error.getMessage())
                );
    }

    @Data
    private static class PredictionRequest {
        @JsonProperty("sensor_id")
        private final Long sensorId;

        @JsonProperty("recent_readings")
        private final List<Double> recentReadings;
    }

    @Data
    private static class PredictionResponse {
        @JsonProperty("sensor_id")
        private Long sensorId;

        @JsonProperty("z_score")
        private Double zScore;

        @JsonProperty("is_anomaly_predicted")
        private boolean anomalyPredicted;
    }
}
