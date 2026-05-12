package com.industrialsense.config;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@ConfigurationProperties("app.security")
@Validated
@Data
@Slf4j
public class AppSecurityProperties {

    @NotBlank
    private String jwtSecret;

    private long jwtExpirationMs = 86400000L;

    @NotBlank
    private String adminUsername;

    @NotBlank
    private String adminPassword;

    /**
     * Warns at startup if a placeholder secret is detected.
     * In production, jwt-secret is bound from ${JWT_SECRET} (no fallback),
     * so @NotBlank enforcement prevents startup if the env var is absent.
     */
    @PostConstruct
    void validateSecrets() {
        if (jwtSecret != null && (jwtSecret.startsWith("dev-") || jwtSecret.startsWith("test-"))) {
            log.warn("[SECURITY] Placeholder JWT secret in use — MUST be replaced before production deployment");
        }
    }
}
