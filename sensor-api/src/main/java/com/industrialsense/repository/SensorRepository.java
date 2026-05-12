package com.industrialsense.repository;

import com.industrialsense.model.Sensor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the {@link Sensor} entity.
 */
@Repository
public interface SensorRepository extends JpaRepository<Sensor, Long> {
    
    /**
     * Checks if a sensor with the exact given name already exists.
     *
     * @param name the sensor name to check
     * @return true if it exists, false otherwise
     */
    boolean existsByName(String name);
}
