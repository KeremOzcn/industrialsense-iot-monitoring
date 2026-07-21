package com.industrialsense.model;

/**
 * Identifies which detection engine triggered an anomaly alert.
 */
public enum AlertSource {
    /** Synchronous threshold breach detected by {@code AnomalyDetectionService}. */
    RULE_ENGINE,

    /** Statistical trend anomaly (Z-score) detected by the AI predictor microservice. */
    AI_PREDICTOR
}
