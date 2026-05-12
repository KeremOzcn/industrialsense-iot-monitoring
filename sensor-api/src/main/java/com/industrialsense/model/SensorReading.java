package com.industrialsense.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.time.Instant;

/**
 * Represents a single data reading collected from an industrial sensor.
 * Maps to the {@code sensor_readings} database table.
 */
@Entity
@Table(name = "sensor_readings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(exclude = "sensor")
public class SensorReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * The sensor that produced this reading.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sensor_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Sensor sensor;

    /**
     * The numerical value of the reading.
     */
    @Column(name = "reading_value", nullable = false)
    private Double value;

    /**
     * The exact time the reading was recorded.
     */
    @Column(nullable = false)
    private Instant timestamp;

    /**
     * Flag indicating if this reading was detected as an anomaly
     * based on the active rules at the time.
     */
    @Column(nullable = false)
    @Builder.Default
    private Boolean isAnomaly = false;
}
