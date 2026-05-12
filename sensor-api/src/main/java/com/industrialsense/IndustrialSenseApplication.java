package com.industrialsense;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.cache.annotation.EnableCaching;

/**
 * Entry point for the IndustrialSense application.
 *
 * <p>This Spring Boot application provides a REST API for managing industrial
 * sensors, ingesting real-time readings, and detecting anomalies using
 * configurable rule-based logic.</p>
 *
 * <p>{@code @EnableScheduling} activates the sensor-simulator module's
 * scheduled data generation tasks.</p>
 *
 * @author IndustrialSense Team
 * @version 1.0.0
 */
@SpringBootApplication
@EnableScheduling
@EnableCaching
public class IndustrialSenseApplication {

    /**
     * Application entry point.
     *
     * @param args command-line arguments (none required)
     */
    public static void main(String[] args) {
        SpringApplication.run(IndustrialSenseApplication.class, args);
    }
}
