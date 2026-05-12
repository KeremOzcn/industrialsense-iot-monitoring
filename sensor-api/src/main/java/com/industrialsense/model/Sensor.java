package com.industrialsense.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
 * Represents an industrial sensor deployed in the factory.
 * Maps to the {@code sensors} database table.
 */
@Entity
@Table(name = "sensors")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString
public class Sensor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Unique identifier/name for the sensor (e.g., "TEMP-01").
     */
    @Column(nullable = false, unique = true)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SensorType type;

    /**
     * Physical location of the sensor in the factory.
     */
    @Column(nullable = false)
    private String location;

    /**
     * Unit of measurement (e.g., "C", "bar", "mm/s").
     */
    @Column(nullable = false)
    private String unit;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
