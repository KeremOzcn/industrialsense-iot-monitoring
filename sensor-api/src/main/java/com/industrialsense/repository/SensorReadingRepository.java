package com.industrialsense.repository;

import com.industrialsense.model.SensorReading;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SensorReadingRepository extends JpaRepository<SensorReading, Long> {

    List<SensorReading> findTop20BySensorIdOrderByTimestampDesc(Long sensorId);

    Optional<SensorReading> findTopBySensorIdOrderByTimestampDesc(Long sensorId);

    @EntityGraph(attributePaths = "sensor")
    Page<SensorReading> findBySensorIdOrderByTimestampDesc(Long sensorId, Pageable pageable);

    @EntityGraph(attributePaths = "sensor")
    Page<SensorReading> findBySensorIdAndIsAnomalyOrderByTimestampDesc(Long sensorId, Boolean isAnomaly, Pageable pageable);

    @EntityGraph(attributePaths = "sensor")
    Page<SensorReading> findByIsAnomalyTrueOrderByTimestampDesc(Pageable pageable);
}
