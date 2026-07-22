package com.industrialsense.service;

import com.industrialsense.config.AlertProperties;
import com.industrialsense.model.AlertSource;
import com.industrialsense.model.AlertStatus;
import com.industrialsense.model.AnomalyAlert;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorType;
import com.industrialsense.model.Severity;
import com.industrialsense.repository.AnomalyAlertRepository;
import com.industrialsense.repository.SensorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailAlertServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private SensorRepository sensorRepository;

    @Mock
    private AnomalyAlertRepository alertRepository;

    private AlertProperties alertProperties;
    private EmailAlertService emailAlertService;
    private Sensor testSensor;

    @BeforeEach
    void setUp() {
        alertProperties = new AlertProperties();
        alertProperties.setEnabled(true);
        alertProperties.setFromAddress("alerts@industrialsense.local");
        alertProperties.setRecipients(List.of("ops@industrialsense.local"));
        alertProperties.setCooldownMinutes(60);

        emailAlertService = new EmailAlertService(mailSender, sensorRepository, alertRepository, alertProperties);

        testSensor = Sensor.builder()
                .id(1L)
                .name("VIBR-01")
                .type(SensorType.VIBRATION)
                .location("Weaving Hall A")
                .unit("mm/s")
                .build();

        // Sensor lookup always happens first (both for rule-based and AI-predicted
        // alerts); stub it leniently so tests that short-circuit on enabled/recipients
        // checks don't need to repeat this stub just to satisfy strict stubbing.
        lenient().when(sensorRepository.findById(1L)).thenReturn(Optional.of(testSensor));
    }

    @Test
    @DisplayName("Sends email and records a SENT alert on success")
    void sendRuleBasedAlert_success() {
        // Range 0.3-2.1 (width 1.8). Value 5.5 exceeds upper bound by 3.4 (>60% of 1.8), so it is critical.
        lenient().when(alertRepository.findTopBySensorIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.empty());

        emailAlertService.sendRuleBasedAlertAsync(1L, 50L, 5.5, 0.3, 2.1, Severity.HIGH, Instant.now());

        verify(mailSender).send(any(SimpleMailMessage.class));

        ArgumentCaptor<AnomalyAlert> captor = ArgumentCaptor.forClass(AnomalyAlert.class);
        verify(alertRepository).save(captor.capture());
        AnomalyAlert saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(AlertStatus.SENT);
        assertThat(saved.getSource()).isEqualTo(AlertSource.RULE_ENGINE);
        assertThat(saved.getSeverity()).isEqualTo(Severity.HIGH);
        assertThat(saved.getRecipientEmail()).isEqualTo("ops@industrialsense.local");
        assertThat(saved.getSensorReadingId()).isEqualTo(50L);
        assertThat(saved.getMessage()).contains("VIBR-01").contains("Weaving Hall A");
    }

    @Test
    @DisplayName("Records a FAILED alert when the mail send throws, without propagating")
    void sendRuleBasedAlert_mailFailure_recordsFailedStatus() {
        // Range 0.3-2.1 (width 1.8). Value 5.5 exceeds upper bound by 3.4 (>60% of 1.8), so it is critical.
        lenient().when(alertRepository.findTopBySensorIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.empty());
        doThrow(new MailSendException("SMTP unreachable")).when(mailSender).send(any(SimpleMailMessage.class));

        emailAlertService.sendRuleBasedAlertAsync(1L, 50L, 5.5, 0.3, 2.1, Severity.HIGH, Instant.now());

        ArgumentCaptor<AnomalyAlert> captor = ArgumentCaptor.forClass(AnomalyAlert.class);
        verify(alertRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(AlertStatus.FAILED);
        assertThat(captor.getValue().getErrorMessage()).contains("SMTP unreachable");
    }

    @Test
    @DisplayName("Skips sending when alerts are disabled")
    void sendRuleBasedAlert_disabled_skipsSilently() {
        alertProperties.setEnabled(false);

        emailAlertService.sendRuleBasedAlertAsync(1L, 50L, 5.5, 0.3, 2.1, Severity.HIGH, Instant.now());

        verifyNoInteractions(mailSender, alertRepository);
    }

    @Test
    @DisplayName("Skips sending when no recipients are configured")
    void sendRuleBasedAlert_noRecipients_skipsSilently() {
        alertProperties.setRecipients(List.of());

        emailAlertService.sendRuleBasedAlertAsync(1L, 50L, 5.5, 0.3, 2.1, Severity.HIGH, Instant.now());

        verifyNoInteractions(mailSender, alertRepository);
    }

    @Test
    @DisplayName("Skips sending while the sensor is within its cooldown window for a non-critical deviation")
    void sendRuleBasedAlert_withinCooldown_skipsSending() {
        AnomalyAlert recentAlert = AnomalyAlert.builder()
                .createdAt(Instant.now().minusSeconds(60))
                .build();
        when(alertRepository.findTopBySensorIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(recentAlert));

        // Range 10-50 (width 40). Value 55 exceeds upper bound by 5 (<60% of 40), so it is NOT critical.
        emailAlertService.sendRuleBasedAlertAsync(1L, 50L, 55.0, 10.0, 50.0, Severity.HIGH, Instant.now());

        verifyNoInteractions(mailSender);
        verify(alertRepository, never()).save(any());
    }

    @Test
    @DisplayName("Bypasses cooldown for a critical HIGH severity deviation exceeding 60% of range")
    void sendRuleBasedAlert_criticalDeviation_bypassesCooldown() {
        AnomalyAlert recentAlert = AnomalyAlert.builder()
                .createdAt(Instant.now().minusSeconds(60))
                .build();
        lenient().when(alertRepository.findTopBySensorIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(recentAlert));

        // Range is 10-50 (width 40). 60% of 40 = 24. Value 95 exceeds upper bound by 45 (>24).
        emailAlertService.sendRuleBasedAlertAsync(1L, 50L, 95.0, 10.0, 50.0, Severity.HIGH, Instant.now());

        verify(mailSender).send(any(SimpleMailMessage.class));
        ArgumentCaptor<AnomalyAlert> captor = ArgumentCaptor.forClass(AnomalyAlert.class);
        verify(alertRepository).save(captor.capture());
        assertThat(captor.getValue().getSubject()).contains("CRITICAL HIGH");
    }

    @Test
    @DisplayName("Respects cooldown for a non-critical HIGH severity deviation")
    void sendRuleBasedAlert_nonCriticalDeviation_respectsCooldown() {
        AnomalyAlert recentAlert = AnomalyAlert.builder()
                .createdAt(Instant.now().minusSeconds(60))
                .build();
        when(alertRepository.findTopBySensorIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.of(recentAlert));

        // Range is 10-50 (width 40). 60% of 40 = 24. Value 55 exceeds upper bound by 5 (<24).
        emailAlertService.sendRuleBasedAlertAsync(1L, 50L, 55.0, 10.0, 50.0, Severity.HIGH, Instant.now());

        verifyNoInteractions(mailSender);
        verify(alertRepository, never()).save(any());
    }

    @Test
    @DisplayName("AI-predicted alert looks up the sensor and sends when found")
    void sendAiPredictedAlert_sensorFound_sends() {
        when(alertRepository.findTopBySensorIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.empty());

        emailAlertService.sendAiPredictedAlertAsync(1L, 6.0, 3.4);

        ArgumentCaptor<AnomalyAlert> captor = ArgumentCaptor.forClass(AnomalyAlert.class);
        verify(alertRepository).save(captor.capture());
        assertThat(captor.getValue().getSource()).isEqualTo(AlertSource.AI_PREDICTOR);
        assertThat(captor.getValue().getSeverity()).isEqualTo(Severity.MEDIUM);
        assertThat(captor.getValue().getSensorReadingId()).isNull();
        assertThat(captor.getValue().getMessage()).contains("Z-score: 3.40");
    }

    @Test
    @DisplayName("AI-predicted alert is a no-op when the sensor no longer exists")
    void sendAiPredictedAlert_sensorMissing_noOp() {
        when(sensorRepository.findById(99L)).thenReturn(Optional.empty());

        emailAlertService.sendAiPredictedAlertAsync(99L, 6.0, 3.4);

        verifyNoInteractions(mailSender, alertRepository);
    }
}
