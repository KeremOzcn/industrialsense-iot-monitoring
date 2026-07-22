package com.industrialsense.service;

import com.industrialsense.dto.BulkReadingItem;
import com.industrialsense.dto.ReadingSubmissionRequest;
import com.industrialsense.dto.SensorOverviewResponse;
import com.industrialsense.dto.SensorReadingResponse;
import com.industrialsense.exception.ResourceNotFoundException;
import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorReading;
import com.industrialsense.model.SensorType;
import com.industrialsense.model.Severity;
import com.industrialsense.repository.SensorReadingRepository;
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
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SensorReadingServiceTest {

    @Mock
    private SensorReadingRepository readingRepository;

    @Mock
    private SensorRepository sensorRepository;

    @Mock
    private SensorService sensorService;

    @Mock
    private AnomalyDetectionService anomalyDetectionService;

    @Mock
    private AIPredictionService aiPredictionService;

    @Mock
    private EmailAlertService emailAlertService;

    private SensorReadingService readingService;

    private Sensor sampleSensor;

    @BeforeEach
    void setUp() {
        readingService = new SensorReadingService(readingRepository, sensorRepository, sensorService,
                anomalyDetectionService, aiPredictionService, emailAlertService);
        sampleSensor = Sensor.builder()
                .id(1L)
                .name("TEMP-01")
                .type(SensorType.TEMPERATURE)
                .location("Hall A")
                .unit("C")
                .build();
    }

    private SensorReading savedReading(Long id, Double value, Boolean anomaly) {
        return SensorReading.builder()
                .id(id)
                .sensor(sampleSensor)
                .value(value)
                .timestamp(Instant.now())
                .isAnomaly(anomaly)
                .build();
    }

    @Test
    @DisplayName("Submit normal reading returns response and triggers AI prediction")
    void submitReading_normal_noAnomaly() {
        ReadingSubmissionRequest request = new ReadingSubmissionRequest(25.0, Instant.now());
        SensorReading reading = savedReading(100L, 25.0, false);
        when(sensorService.getSensorById(1L)).thenReturn(sampleSensor);
        when(anomalyDetectionService.evaluateReading(any(SensorReading.class))).thenReturn(null);
        when(readingRepository.save(any(SensorReading.class))).thenReturn(reading);

        SensorReadingResponse response = readingService.submitReading(1L, request);

        assertThat(response.sensorId()).isEqualTo(1L);
        assertThat(response.value()).isEqualTo(25.0);
        assertThat(response.isAnomaly()).isFalse();
        verify(aiPredictionService).predictFutureAnomalyAsync(1L);
        verify(emailAlertService, never()).sendRuleBasedAlertAsync(any(), any(), anyDouble(), anyDouble(), anyDouble(), any(), any());
    }

    @Test
    @DisplayName("Submit anomalous reading dispatches alert and returns flagged response")
    void submitReading_anomaly_dispatchesAlert() {
        ReadingSubmissionRequest request = new ReadingSubmissionRequest(99.0, Instant.now());
        SensorReading reading = savedReading(101L, 99.0, true);
        AnomalyRule rule = AnomalyRule.builder()
                .id(10L)
                .sensor(sampleSensor)
                .minThreshold(10.0)
                .maxThreshold(50.0)
                .severity(Severity.HIGH)
                .build();
        when(sensorService.getSensorById(1L)).thenReturn(sampleSensor);
        when(anomalyDetectionService.evaluateReading(any(SensorReading.class))).thenAnswer(invocation -> {
            SensorReading evaluated = invocation.getArgument(0);
            evaluated.setIsAnomaly(true);
            return rule;
        });
        when(readingRepository.save(any(SensorReading.class))).thenAnswer(invocation -> {
            SensorReading saved = invocation.getArgument(0);
            saved.setId(101L);
            return saved;
        });

        SensorReadingResponse response = readingService.submitReading(1L, request);

        assertThat(response.isAnomaly()).isTrue();
        verify(emailAlertService).sendRuleBasedAlertAsync(eq(1L), eq(101L), eq(99.0), eq(10.0), eq(50.0), eq(Severity.HIGH), any(Instant.class));
        verify(aiPredictionService).predictFutureAnomalyAsync(1L);
    }

    @Test
    @DisplayName("Submit reading with null timestamp uses current time")
    void submitReading_nullTimestamp_usesNow() {
        ReadingSubmissionRequest request = new ReadingSubmissionRequest(25.0, null);
        SensorReading reading = savedReading(100L, 25.0, false);
        when(sensorService.getSensorById(1L)).thenReturn(sampleSensor);
        when(anomalyDetectionService.evaluateReading(any(SensorReading.class))).thenReturn(null);
        when(readingRepository.save(any(SensorReading.class))).thenReturn(reading);

        SensorReadingResponse response = readingService.submitReading(1L, request);

        assertThat(response.timestamp()).isNotNull();
    }

    @Test
    @DisplayName("Get readings for unknown sensor throws ResourceNotFoundException")
    void getReadings_unknownSensor_throws() {
        when(sensorService.getSensorById(99L)).thenThrow(new ResourceNotFoundException("Sensor not found"));

        assertThatThrownBy(() -> readingService.getReadings(99L, false, PageRequest.of(0, 10)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Get readings returns all readings when anomalyOnly is false")
    void getReadings_all_returnsPage() {
        Pageable pageable = PageRequest.of(0, 10);
        SensorReading reading = savedReading(1L, 25.0, false);
        Page<SensorReading> page = new PageImpl<>(List.of(reading), pageable, 1);
        when(sensorService.getSensorById(1L)).thenReturn(sampleSensor);
        when(readingRepository.findBySensorIdOrderByTimestampDesc(1L, pageable)).thenReturn(page);

        Page<SensorReadingResponse> result = readingService.getReadings(1L, false, pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).value()).isEqualTo(25.0);
    }

    @Test
    @DisplayName("Get readings returns only anomalies when anomalyOnly is true")
    void getReadings_anomalyOnly_returnsAnomalies() {
        Pageable pageable = PageRequest.of(0, 10);
        SensorReading reading = savedReading(1L, 99.0, true);
        Page<SensorReading> page = new PageImpl<>(List.of(reading), pageable, 1);
        when(sensorService.getSensorById(1L)).thenReturn(sampleSensor);
        when(readingRepository.findBySensorIdAndIsAnomalyOrderByTimestampDesc(1L, true, pageable)).thenReturn(page);

        Page<SensorReadingResponse> result = readingService.getReadings(1L, true, pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).isAnomaly()).isTrue();
    }

    @Test
    @DisplayName("Get all anomalies returns flagged readings")
    void getAllAnomalies_returnsAnomalies() {
        Pageable pageable = PageRequest.of(0, 10);
        SensorReading reading = savedReading(1L, 99.0, true);
        Page<SensorReading> page = new PageImpl<>(List.of(reading), pageable, 1);
        when(readingRepository.findByIsAnomalyTrueOrderByTimestampDesc(pageable)).thenReturn(page);

        Page<SensorReadingResponse> result = readingService.getAllAnomalies(pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).isAnomaly()).isTrue();
    }

    @Test
    @DisplayName("Bulk submission records readings for known sensors and skips unknown ones")
    void submitBulkReadings_mixedSensors_recordsAndSkips() {
        Sensor unknownSensor = Sensor.builder().id(2L).name("UNKNOWN").build();
        SensorReading saved = savedReading(10L, 25.0, false);
        when(sensorService.getSensorById(1L)).thenReturn(sampleSensor);
        when(sensorService.getSensorById(2L)).thenThrow(new ResourceNotFoundException("Sensor not found"));
        when(anomalyDetectionService.evaluateReading(any(SensorReading.class))).thenReturn(null);
        when(readingRepository.save(any(SensorReading.class))).thenReturn(saved);

        List<SensorReadingResponse> responses = readingService.submitBulkReadings(List.of(
                new BulkReadingItem(1L, 25.0, Instant.now()),
                new BulkReadingItem(2L, 30.0, Instant.now())));

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).sensorId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Get sensors overview maps latest reading per sensor")
    void getSensorsOverview_mapsLatestReading() {
        SensorReading latest = savedReading(5L, 42.0, false);
        when(sensorRepository.findAll()).thenReturn(List.of(sampleSensor));
        when(readingRepository.findTopBySensorIdOrderByTimestampDesc(1L)).thenReturn(Optional.of(latest));

        List<SensorOverviewResponse> result = readingService.getSensorsOverview();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).latestValue()).isEqualTo(42.0);
        assertThat(result.get(0).isAnomaly()).isFalse();
    }

    @Test
    @DisplayName("Get sensors overview handles sensor with no readings")
    void getSensorsOverview_noReadings_mapsNulls() {
        when(sensorRepository.findAll()).thenReturn(List.of(sampleSensor));
        when(readingRepository.findTopBySensorIdOrderByTimestampDesc(1L)).thenReturn(Optional.empty());

        List<SensorOverviewResponse> result = readingService.getSensorsOverview();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).latestValue()).isNull();
        assertThat(result.get(0).latestTimestamp()).isNull();
        assertThat(result.get(0).isAnomaly()).isFalse();
    }
}
