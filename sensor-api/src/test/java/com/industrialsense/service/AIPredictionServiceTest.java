package com.industrialsense.service;

import com.industrialsense.model.SensorReading;
import com.industrialsense.repository.SensorReadingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AIPredictionServiceTest {

    @Mock
    private WebClient predictorWebClient;

    @Mock
    private SensorReadingRepository readingRepository;

    @Mock
    private EmailAlertService emailAlertService;

    private AIPredictionService aiPredictionService;

    @BeforeEach
    void setUp() {
        aiPredictionService = new AIPredictionService(predictorWebClient, readingRepository, emailAlertService);
    }

    private SensorReading reading(double value) {
        return SensorReading.builder()
                .value(value)
                .timestamp(Instant.now())
                .build();
    }

    @Test
    @DisplayName("Does nothing when fewer than 5 readings are available")
    void predictFutureAnomalyAsync_insufficientReadings_noCall() {
        when(readingRepository.findTop20BySensorIdOrderByTimestampDesc(1L)).thenReturn(List.of(
                reading(1.0), reading(2.0), reading(3.0), reading(4.0)));

        aiPredictionService.predictFutureAnomalyAsync(1L);

        verify(predictorWebClient, never()).post();
    }

    @Test
    @DisplayName("Calls predictor when enough readings are available")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void predictFutureAnomalyAsync_sufficientReadings_callsPredictor() {
        List<SensorReading> readings = List.of(
                reading(1.0), reading(2.0), reading(3.0), reading(4.0), reading(5.0));
        when(readingRepository.findTop20BySensorIdOrderByTimestampDesc(1L)).thenReturn(readings);

        WebClient.RequestBodyUriSpec uriSpec = mock(WebClient.RequestBodyUriSpec.class);
        WebClient.RequestBodySpec bodySpec = mock(WebClient.RequestBodySpec.class);
        WebClient.ResponseSpec responseSpec = mock(WebClient.ResponseSpec.class);

        when(predictorWebClient.post()).thenReturn(uriSpec);
        when(uriSpec.uri("/predict")).thenReturn(bodySpec);
        doReturn(bodySpec).when(bodySpec).bodyValue(any());
        lenient().when(bodySpec.retrieve()).thenReturn(responseSpec);
        lenient().when(responseSpec.bodyToMono(any(Class.class))).thenReturn(Mono.empty());

        aiPredictionService.predictFutureAnomalyAsync(1L);

        verify(predictorWebClient).post();
    }

    @Test
    @DisplayName("Does nothing when no readings exist")
    void predictFutureAnomalyAsync_noReadings_noCall() {
        when(readingRepository.findTop20BySensorIdOrderByTimestampDesc(1L)).thenReturn(Collections.emptyList());

        aiPredictionService.predictFutureAnomalyAsync(1L);

        verify(predictorWebClient, never()).post();
    }
}
