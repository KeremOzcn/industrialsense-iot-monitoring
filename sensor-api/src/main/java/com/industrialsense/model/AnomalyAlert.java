package com.industrialsense.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/**
 * Audit record of an anomaly alert email the system attempted to send,
 * regardless of delivery outcome. Maps to the {@code anomaly_alerts} table.
 */
@Entity
@Table(name = "anomaly_alerts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(exclude = "sensor")
public class AnomalyAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * The sensor whose reading triggered this alert.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sensor_id", nullable = false)
    private Sensor sensor;

    /**
     * The reading that triggered this alert, when known (rule-engine alerts
     * always have one; AI-predicted alerts reference the latest reading).
     */
    @Column(name = "sensor_reading_id")
    private Long sensorReadingId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Severity severity;

    /**
     * Which detection engine (rule engine or AI predictor) triggered this alert.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AlertSource source;

    @Column(name = "recipient_email", nullable = false)
    private String recipientEmail;

    @Column(nullable = false)
    private String subject;

    @Column(nullable = false)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AlertStatus status;

    /**
     * Populated when {@link #status} is {@link AlertStatus#FAILED}.
     */
    @Column(name = "error_message")
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
