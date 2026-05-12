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

/**
 * Defines the acceptable operating thresholds for a specific sensor.
 * Readings falling outside these bounds are flagged as anomalies.
 * Maps to the {@code anomaly_rules} database table.
 */
@Entity
@Table(name = "anomaly_rules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(exclude = "sensor")
public class AnomalyRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * The sensor this rule applies to.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sensor_id", nullable = false)
    private Sensor sensor;

    /**
     * The minimum acceptable value. Readings strictly below this are anomalous.
     */
    @Column(nullable = false)
    private Double minThreshold;

    /**
     * The maximum acceptable value. Readings strictly above this are anomalous.
     */
    @Column(nullable = false)
    private Double maxThreshold;

    /**
     * The severity level to assign to an anomaly detected by this rule.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Severity severity;
}
