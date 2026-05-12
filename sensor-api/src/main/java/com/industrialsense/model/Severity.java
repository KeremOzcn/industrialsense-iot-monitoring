package com.industrialsense.model;

/**
 * Represents the severity level of a detected anomaly based on rule thresholds.
 */
public enum Severity {
    /** A minor deviation from the normal operating range. */
    LOW,
    
    /** A significant deviation that requires monitoring. */
    MEDIUM,
    
    /** A critical deviation that may indicate imminent equipment failure. */
    HIGH
}
