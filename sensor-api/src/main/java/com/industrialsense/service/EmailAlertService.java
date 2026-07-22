package com.industrialsense.service;

import com.industrialsense.config.AlertProperties;
import com.industrialsense.dto.AnomalyAlertResponse;
import com.industrialsense.model.AlertSource;
import com.industrialsense.model.AlertStatus;
import com.industrialsense.model.AnomalyAlert;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorType;
import com.industrialsense.model.Severity;
import com.industrialsense.repository.AnomalyAlertRepository;
import com.industrialsense.repository.SensorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sends anomaly alert emails when the rule engine or the AI predictor detects
 * a problem, and records every attempt (success or failure) in the
 * {@code anomaly_alerts} audit trail. Alert content is template-based rather
 * than LLM-generated: it is composed deterministically from the detection
 * data, which keeps this feature free of external API dependencies.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EmailAlertService {

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private static final Map<SensorType, String> RECOMMENDED_ACTIONS = buildRecommendedActions();

    /**
     * Percentage of the expected range that, when exceeded by a HIGH severity
     * rule-engine anomaly, bypasses the normal cooldown and sends an immediate
     * critical alert. Prevents silently missing severe excursions while still
     * throttling routine threshold breaches.
     */
    private static final double CRITICAL_DEVIATION_PERCENT = 0.60;

    private final JavaMailSender mailSender;
    private final SensorRepository sensorRepository;
    private final AnomalyAlertRepository alertRepository;
    private final AlertProperties alertProperties;

    /**
     * Per-sensor mutex serializing the cooldown check + send + audit-save
     * sequence, so a rule-engine alert and an AI-predictor alert firing for
     * the same sensor at nearly the same instant can't both slip past the
     * cooldown check before either has recorded its alert. In-JVM locking is
     * sufficient here since this application is a single instance; it would
     * need to move to a DB-level lock (e.g. a Postgres advisory lock) if this
     * service were ever scaled horizontally.
     */
    private final Map<Long, Object> sensorLocks = new ConcurrentHashMap<>();

    /**
     * Raises an alert for a synchronous rule-engine threshold breach.
     * Runs off the request thread so a slow/unreachable SMTP server never
     * delays the reading-submission response. Takes plain values rather than
     * the JPA-managed {@code SensorReading}/{@code AnomalyRule} entities so
     * nothing tied to the caller's persistence context crosses the thread
     * boundary; the sensor is re-fetched fresh inside this method's own
     * transaction, same as {@link #sendAiPredictedAlertAsync}.
     */
    @Async("taskExecutor")
    public void sendRuleBasedAlertAsync(Long sensorId, Long readingId, double value,
                                         double minThreshold, double maxThreshold,
                                         Severity severity, Instant timestamp) {
        withSensor(sensorId, sensor -> raiseAlert(sensor, readingId, value, minThreshold, maxThreshold,
                severity, AlertSource.RULE_ENGINE, timestamp, null));
    }

    /**
     * Raises an alert for an AI-predicted statistical trend anomaly (Z-score).
     */
    @Async("taskExecutor")
    public void sendAiPredictedAlertAsync(Long sensorId, double latestValue, double zScore) {
        withSensor(sensorId, sensor -> raiseAlert(sensor, null, latestValue, null, null, Severity.MEDIUM,
                AlertSource.AI_PREDICTOR, Instant.now(), zScore));
    }

    @Transactional(readOnly = true)
    public Page<AnomalyAlertResponse> getAlerts(Pageable pageable) {
        return alertRepository.findAllByOrderByCreatedAtDesc(pageable).map(AnomalyAlertResponse::from);
    }

    @SuppressWarnings("null") // Spring Data findById() @NonNull generic not resolved by IDE null checker
    private void withSensor(Long sensorId, java.util.function.Consumer<Sensor> action) {
        sensorRepository.findById(sensorId).ifPresentOrElse(action,
                () -> log.warn("Cannot send anomaly alert: sensor {} no longer exists.", sensorId));
    }

    // No @Transactional here: it would be a no-op anyway (Spring's proxy-based
    // AOP never applies to private methods), and there's no cross-call
    // atomicity to gain — a mail send can't be rolled back regardless. Each
    // repository call below already gets its own transaction from Spring Data
    // JPA's SimpleJpaRepository, which is all the consistency this needs.
    private void raiseAlert(Sensor sensor, Long readingId, double value, Double minThreshold, Double maxThreshold,
                             Severity severity, AlertSource source, Instant timestamp, Double zScore) {
        if (!alertProperties.isEnabled()) {
            return;
        }
        if (alertProperties.getRecipients().isEmpty()) {
            log.warn("No alert recipients configured; skipping {} alert for sensor {}.", source, sensor.getName());
            return;
        }

        Object lock = sensorLocks.computeIfAbsent(sensor.getId(), id -> new Object());
        synchronized (lock) {
            boolean critical = isCriticalDeviation(value, minThreshold, maxThreshold, severity);
            if (!critical && isInCooldown(sensor.getId())) {
                log.debug("Sensor {} is within its alert cooldown window; skipping alert.", sensor.getName());
                return;
            }
            if (critical) {
                log.warn("Sensor {} triggered a critical alert ({}% beyond expected range); bypassing cooldown.",
                        sensor.getName(), (int) (CRITICAL_DEVIATION_PERCENT * 100));
            }
            dispatchToRecipients(sensor, readingId, value, minThreshold, maxThreshold, severity, source,
                    timestamp, zScore, critical);
        }
    }

    @SuppressWarnings("null") // Spring Data save() @NonNull generic not resolved by IDE null checker
    private void dispatchToRecipients(Sensor sensor, Long readingId, double value, Double minThreshold,
                                       Double maxThreshold, Severity severity, AlertSource source,
                                       Instant timestamp, Double zScore, boolean critical) {
        String severityLabel = critical ? "CRITICAL " + severity : severity.toString();
        String subject = String.format(Locale.ROOT, "[IndustrialSense] %s anomaly detected - %s (%s)",
                severityLabel, sensor.getName(), sensor.getLocation());
        String body = buildBody(sensor, value, minThreshold, maxThreshold, severity, source, timestamp, zScore);

        for (String recipient : alertProperties.getRecipients()) {
            AnomalyAlert.AnomalyAlertBuilder alertBuilder = AnomalyAlert.builder()
                    .sensor(sensor)
                    .sensorReadingId(readingId)
                    .severity(severity)
                    .source(source)
                    .recipientEmail(recipient)
                    .subject(subject)
                    .message(body);
            try {
                send(recipient, subject, body);
                alertRepository.save(alertBuilder.status(AlertStatus.SENT).build());
            } catch (RuntimeException ex) {
                // Broad catch is intentional: a mail-send failure (MailException) or an
                // audit-save failure (e.g. DataAccessException) for one recipient must not
                // abort processing of the remaining recipients in this loop.
                log.error("Failed to process anomaly alert email for {}: {}", recipient, ex.getMessage());
                try {
                    alertRepository.save(alertBuilder.status(AlertStatus.FAILED)
                            .errorMessage(ex.getMessage()).build());
                } catch (RuntimeException persistEx) {
                    log.error("Failed to persist alert audit record for {}: {}", recipient, persistEx.getMessage());
                }
            }
        }
    }

    private void send(String recipient, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(alertProperties.getFromAddress());
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }

    private boolean isInCooldown(Long sensorId) {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(alertProperties.getCooldownMinutes()));
        return alertRepository.findTopBySensorIdOrderByCreatedAtDesc(sensorId)
                .map(alert -> alert.getCreatedAt().isAfter(cutoff))
                .orElse(false);
    }

    /**
     * Determines whether a rule-engine threshold breach is severe enough to
     * bypass the per-sensor cooldown. Only applies when both thresholds are
     * defined and the declared severity is HIGH; the deviation must exceed the
     * configured percentage of the expected operating range.
     */
    private boolean isCriticalDeviation(double value, Double minThreshold, Double maxThreshold, Severity severity) {
        if (severity != Severity.HIGH || minThreshold == null || maxThreshold == null) {
            return false;
        }
        double range = maxThreshold - minThreshold;
        if (range <= 0) {
            return false;
        }
        double deviation = (value < minThreshold) ? (minThreshold - value) : (value - maxThreshold);
        return deviation > range * CRITICAL_DEVIATION_PERCENT;
    }

    private String buildBody(Sensor sensor, double value, Double minThreshold, Double maxThreshold,
                              Severity severity, AlertSource source, Instant timestamp, Double zScore) {
        String expectedRange = (minThreshold != null && maxThreshold != null)
                ? String.format(Locale.ROOT, "%.2f - %.2f %s", minThreshold, maxThreshold, sensor.getUnit())
                : "N/A (statistical trend anomaly)";
        String detectionDetail = (source == AlertSource.AI_PREDICTOR && zScore != null)
                ? String.format(Locale.ROOT, "AI Predictor (Z-score: %.2f)", zScore)
                : "Rule Engine";
        String recommendedAction = RECOMMENDED_ACTIONS.getOrDefault(sensor.getType(),
                "Inspect the equipment and verify readings return to the expected range.");

        return String.format(Locale.ROOT, """
                Anomaly Detected - IndustrialSense Monitoring

                Sensor:      %s (%s)
                Location:    %s
                Value:       %.2f %s
                Expected:    %s
                Severity:    %s
                Detected by: %s
                Timestamp:   %s

                Recommended action:
                  %s

                This is an automated alert from the IndustrialSense monitoring system.
                """,
                sensor.getName(), sensor.getType(),
                sensor.getLocation(),
                value, sensor.getUnit(),
                expectedRange,
                severity,
                detectionDetail,
                TIMESTAMP_FORMAT.format(timestamp),
                recommendedAction);
    }

    private static Map<SensorType, String> buildRecommendedActions() {
        Map<SensorType, String> actions = new EnumMap<>(SensorType.class);
        actions.put(SensorType.TEMPERATURE,
                "Check HVAC/cooling systems and verify the equipment is not overheating.");
        actions.put(SensorType.HUMIDITY,
                "Inspect the humidifier/dehumidifier; sustained deviation risks yarn quality defects.");
        actions.put(SensorType.VIBRATION,
                "Inspect bearing wear and shaft alignment; schedule maintenance to prevent failure.");
        actions.put(SensorType.THREAD_TENSION,
                "Check tensioner calibration and yarn path; risk of thread breakage or density defects.");
        actions.put(SensorType.RPM,
                "Verify motor drive settings and mechanical load; check for belt slippage or blockages.");
        actions.put(SensorType.POWER_CONSUMPTION,
                "Check for electrical faults or unusual load; investigate possible malfunction.");
        return actions;
    }
}
