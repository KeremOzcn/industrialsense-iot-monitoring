package com.industrialsense.repository;

import com.industrialsense.model.AnomalyAlert;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data JPA repository for the {@link AnomalyAlert} audit trail.
 */
@Repository
public interface AnomalyAlertRepository extends JpaRepository<AnomalyAlert, Long> {

    /**
     * Finds the most recently created alert for a sensor, used to enforce
     * the per-sensor alert cooldown window.
     *
     * @param sensorId the ID of the sensor
     * @return the latest alert for the sensor, if any
     */
    Optional<AnomalyAlert> findTopBySensorIdOrderByCreatedAtDesc(Long sensorId);

    @EntityGraph(attributePaths = "sensor")
    Page<AnomalyAlert> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
