package com.industrialsense.dto;

import com.industrialsense.model.AlertSource;
import com.industrialsense.model.AlertStatus;
import com.industrialsense.model.AnomalyAlert;
import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorReading;
import com.industrialsense.model.SensorType;
import com.industrialsense.model.Severity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class DtoMappingTest {

    private Sensor sampleSensor() {
        return Sensor.builder()
                .id(1L)
                .name("TEMP-01")
                .type(SensorType.TEMPERATURE)
                .location("Hall A")
                .unit("C")
                .createdAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("SensorOverviewResponse maps sensor with latest reading")
    void sensorOverviewResponse_withReading() {
        Sensor sensor = sampleSensor();
        SensorReading reading = SensorReading.builder()
                .id(10L)
                .sensor(sensor)
                .value(42.0)
                .timestamp(Instant.now())
                .isAnomaly(true)
                .build();

        SensorOverviewResponse response = SensorOverviewResponse.from(sensor, reading);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("TEMP-01");
        assertThat(response.latestValue()).isEqualTo(42.0);
        assertThat(response.isAnomaly()).isTrue();
    }

    @Test
    @DisplayName("SensorOverviewResponse maps sensor without latest reading")
    void sensorOverviewResponse_withoutReading() {
        Sensor sensor = sampleSensor();

        SensorOverviewResponse response = SensorOverviewResponse.from(sensor, null);

        assertThat(response.latestValue()).isNull();
        assertThat(response.latestTimestamp()).isNull();
        assertThat(response.isAnomaly()).isFalse();
    }

    @Test
    @DisplayName("AnomalyAlertResponse maps alert correctly")
    void anomalyAlertResponse_mapsAlert() {
        Sensor sensor = sampleSensor();
        AnomalyAlert alert = AnomalyAlert.builder()
                .id(100L)
                .sensor(sensor)
                .sensorReadingId(50L)
                .severity(Severity.HIGH)
                .source(AlertSource.RULE_ENGINE)
                .recipientEmail("ops@example.com")
                .subject("Anomaly")
                .status(AlertStatus.SENT)
                .createdAt(Instant.now())
                .build();

        AnomalyAlertResponse response = AnomalyAlertResponse.from(alert);

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.sensorId()).isEqualTo(1L);
        assertThat(response.sensorName()).isEqualTo("TEMP-01");
        assertThat(response.sensorReadingId()).isEqualTo(50L);
        assertThat(response.severity()).isEqualTo(Severity.HIGH);
        assertThat(response.source()).isEqualTo(AlertSource.RULE_ENGINE);
        assertThat(response.recipientEmail()).isEqualTo("ops@example.com");
        assertThat(response.status()).isEqualTo(AlertStatus.SENT);
    }

    @Test
    @DisplayName("AnomalyRuleResponse maps rule correctly")
    void anomalyRuleResponse_mapsRule() {
        Sensor sensor = sampleSensor();
        AnomalyRule rule = AnomalyRule.builder()
                .id(20L)
                .sensor(sensor)
                .minThreshold(10.0)
                .maxThreshold(50.0)
                .severity(Severity.MEDIUM)
                .build();

        AnomalyRuleResponse response = AnomalyRuleResponse.from(rule);

        assertThat(response.id()).isEqualTo(20L);
        assertThat(response.sensorId()).isEqualTo(1L);
        assertThat(response.minThreshold()).isEqualTo(10.0);
        assertThat(response.maxThreshold()).isEqualTo(50.0);
        assertThat(response.severity()).isEqualTo(Severity.MEDIUM);
    }

    @Test
    @DisplayName("ApiResponse success factory sets data and message")
    void apiResponse_success() {
        ApiResponse<String> response = ApiResponse.success("payload", "Done");

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getData()).isEqualTo("payload");
        assertThat(response.getMessage()).isEqualTo("Done");
        assertThat(response.getTimestamp()).isNotNull();
    }

    @Test
    @DisplayName("ApiResponse error factory sets message and no data")
    void apiResponse_error() {
        ApiResponse<String> response = ApiResponse.error("Failed");

        assertThat(response.isSuccess()).isFalse();
        assertThat(response.getData()).isNull();
        assertThat(response.getMessage()).isEqualTo("Failed");
        assertThat(response.getTimestamp()).isNotNull();
    }
}
