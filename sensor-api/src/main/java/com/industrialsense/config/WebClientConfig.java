package com.industrialsense.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
@RequiredArgsConstructor
public class WebClientConfig {

    private final AiPredictorProperties predictorProps;

    @Bean
    public WebClient predictorWebClient(WebClient.Builder builder) {
        return builder.baseUrl(predictorProps.getUrl()).build();
    }
}
