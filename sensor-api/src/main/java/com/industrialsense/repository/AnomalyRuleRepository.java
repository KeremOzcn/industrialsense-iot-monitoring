package com.industrialsense.repository;

import com.industrialsense.model.AnomalyRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Spring Data JPA repository for the {@link AnomalyRule} entity.
 */
@Repository
public interface AnomalyRuleRepository extends JpaRepository<AnomalyRule, Long> {

    /**
     * Finds all active rules for a given sensor.
     *
     * @param sensorId the ID of the sensor
     * @return a list of active anomaly rules
     */
    List<AnomalyRule> findBySensorId(Long sensorId);
}
