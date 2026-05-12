-- ==============================================================
--  IndustrialSense — Initial Schema
--  Managed by Flyway; applied only on the prod (PostgreSQL) profile.
-- ==============================================================

CREATE TABLE sensors (
    id         BIGSERIAL    PRIMARY KEY,
    name       VARCHAR(255) NOT NULL UNIQUE,
    type       VARCHAR(50)  NOT NULL,
    location   VARCHAR(255) NOT NULL,
    unit       VARCHAR(50)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE sensor_readings (
    id            BIGSERIAL        PRIMARY KEY,
    sensor_id     BIGINT           NOT NULL REFERENCES sensors(id) ON DELETE CASCADE,
    reading_value DOUBLE PRECISION NOT NULL,
    timestamp     TIMESTAMPTZ      NOT NULL,
    is_anomaly    BOOLEAN          NOT NULL DEFAULT FALSE
);

CREATE TABLE anomaly_rules (
    id            BIGSERIAL        PRIMARY KEY,
    sensor_id     BIGINT           NOT NULL REFERENCES sensors(id) ON DELETE CASCADE,
    min_threshold DOUBLE PRECISION NOT NULL,
    max_threshold DOUBLE PRECISION NOT NULL,
    severity      VARCHAR(50)      NOT NULL
);

-- Indexes for common query patterns
CREATE INDEX idx_readings_sensor_id ON sensor_readings(sensor_id);
CREATE INDEX idx_readings_timestamp ON sensor_readings(timestamp DESC);
CREATE INDEX idx_readings_anomaly   ON sensor_readings(is_anomaly) WHERE is_anomaly = TRUE;
CREATE INDEX idx_rules_sensor_id    ON anomaly_rules(sensor_id);
