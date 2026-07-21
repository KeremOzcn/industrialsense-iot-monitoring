package com.industrialsense.model;

/**
 * Delivery outcome of an anomaly alert email.
 */
public enum AlertStatus {
    /** The email was handed off to the SMTP server successfully. */
    SENT,

    /** The email failed to send; see {@code AnomalyAlert#getErrorMessage()}. */
    FAILED
}
