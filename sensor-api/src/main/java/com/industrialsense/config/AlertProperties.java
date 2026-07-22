package com.industrialsense.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Configuration for anomaly email alerts, bound from {@code app.alerts.*}.
 */
@Component
@ConfigurationProperties("app.alerts")
@Data
public class AlertProperties {

    /**
     * Master switch. When {@code false}, no alert emails are sent or logged.
     */
    private boolean enabled = true;

    private String fromAddress = "alerts@industrialsense.local";

    /**
     * Email addresses to notify. Bound from a comma-separated value
     * (e.g. {@code ALERT_RECIPIENTS=ops@x.com,oncall@x.com}).
     */
    private List<String> recipients = List.of();

    /**
     * Minimum time between two alerts for the same sensor, to avoid flooding
     * recipients while a sensor remains in a sustained anomalous state.
     */
    private int cooldownMinutes = 60;
}
