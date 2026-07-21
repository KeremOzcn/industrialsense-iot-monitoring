-- ==============================================================
--  IndustrialSense — Anomaly Alert Audit Trail
--  Managed by Flyway. Records every email alert the system attempts
--  to send when an anomaly is detected (rule engine or AI predictor),
--  regardless of delivery success, for traceability.
-- ==============================================================

CREATE TABLE anomaly_alerts (
    id                BIGSERIAL    PRIMARY KEY,
    -- RESTRICT (not CASCADE): this is an audit trail — deleting a sensor must
    -- not silently destroy its alert history.
    sensor_id         BIGINT       NOT NULL REFERENCES sensors(id) ON DELETE RESTRICT,
    sensor_reading_id BIGINT       REFERENCES sensor_readings(id) ON DELETE SET NULL,
    severity          VARCHAR(50)  NOT NULL,
    source            VARCHAR(50)  NOT NULL,
    recipient_email   VARCHAR(255) NOT NULL,
    subject           VARCHAR(255) NOT NULL,
    message           TEXT         NOT NULL,
    status            VARCHAR(50)  NOT NULL,
    error_message     TEXT,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Indexes for common query patterns
CREATE INDEX idx_alerts_sensor_id  ON anomaly_alerts(sensor_id);
CREATE INDEX idx_alerts_created_at ON anomaly_alerts(created_at DESC);
