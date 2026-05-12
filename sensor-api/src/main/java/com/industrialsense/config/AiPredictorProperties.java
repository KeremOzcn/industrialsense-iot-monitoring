package com.industrialsense.config;

import lombok.Data;
import lombok.NonNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("ai.predictor")
@Data
public class AiPredictorProperties {

    @NonNull
    private String url = "http://localhost:8000";
}
