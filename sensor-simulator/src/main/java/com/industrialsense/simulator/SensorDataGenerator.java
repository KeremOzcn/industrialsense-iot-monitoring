package com.industrialsense.simulator;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

@Component
@ConditionalOnProperty(name = "sensor.simulator.enabled", havingValue = "true", matchIfMissing = true)
public class SensorDataGenerator {

    private static final Logger log = LoggerFactory.getLogger(SensorDataGenerator.class);

    private final RestTemplate restTemplate;
    private final Random random = new Random();
    private final AtomicReference<String> cachedToken = new AtomicReference<>();

    @Value("${server.port:8080}")
    private String serverPort;

    @Value("${sensor.simulator.anomaly-injection-rate:0.10}")
    private double anomalyRate;

    @Value("${sensor.simulator.noise-percentage:5}")
    private int noisePercentage;

    @Value("${sensor.simulator.api-username:admin}")
    private String apiUsername;

    @Value("${sensor.simulator.api-password:admin123}")
    private String apiPassword;

    public SensorDataGenerator() {
        this.restTemplate = new RestTemplate();
    }

    @PostConstruct
    public void authenticate() {
        try {
            String loginUrl = "http://localhost:" + serverPort + "/api/auth/login";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, String> credentials = Map.of("username", apiUsername, "password", apiPassword);
            HttpEntity<Map<String, String>> request = new HttpEntity<>(credentials, headers);

            ResponseEntity<LoginResponse> response = restTemplate.postForEntity(loginUrl, request, LoginResponse.class);
            if (response.getBody() != null && response.getBody().success() && response.getBody().data() != null) {
                cachedToken.set(response.getBody().data().token());
                log.info("[SIMULATOR] Authenticated successfully");
            }
        } catch (Exception e) {
            log.warn("[SIMULATOR] Could not authenticate at startup (will retry on first tick): {}", e.getMessage());
        }
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String token = cachedToken.get();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private String getApiBaseUrl() {
        return "http://localhost:" + serverPort + "/api/sensors";
    }

    @Scheduled(fixedRateString = "${sensor.simulator.interval-ms:5000}")
    @SuppressWarnings("unchecked")
    public void generateData() {
        try {
            String url = getApiBaseUrl();
            HttpEntity<Void> entity = new HttpEntity<>(authHeaders());
            ResponseEntity<ApiResponse> response = restTemplate.exchange(url, HttpMethod.GET, entity, ApiResponse.class);

            ApiResponse body = response.getBody();
            if (body == null || !body.isSuccess()) {
                return;
            }

            // getAllSensors returns a Page — extract the "content" list
            Map<String, Object> page = (Map<String, Object>) body.getData();
            if (page == null) return;

            List<Map<String, Object>> sensors = (List<Map<String, Object>>) page.get("content");
            if (sensors == null || sensors.isEmpty()) {
                return;
            }

            for (Map<String, Object> sensor : sensors) {
                Long id = ((Number) sensor.get("id")).longValue();
                String type = (String) sensor.get("type");
                String name = (String) sensor.get("name");

                double baseValue = getBaseValueForType(type);
                double finalValue = applyNoiseAndAnomalies(baseValue, type, name);

                submitReading(id, finalValue);
            }

        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("[SIMULATOR] Token expired, re-authenticating...");
            cachedToken.set(null);
            authenticate();
        } catch (Exception e) {
            log.debug("Simulator failed to communicate with API: {}", e.getMessage());
        }
    }

    private double getBaseValueForType(String type) {
        return switch (type) {
            case "TEMPERATURE"       -> 22.0 + random.nextDouble() * 16.0;   // 22–38 °C
            case "HUMIDITY"          -> 58.0 + random.nextDouble() * 18.0;   // 58–76 %RH
            case "VIBRATION"         -> 0.3  + random.nextDouble() * 1.8;    // 0.3–2.1 mm/s
            case "THREAD_TENSION"    -> 90.0 + random.nextDouble() * 80.0;   // 90–170 cN
            case "RPM"               -> 380.0 + random.nextDouble() * 330.0; // 380–710 dev/dak
            case "POWER_CONSUMPTION" -> 30.0 + random.nextDouble() * 70.0;   // 30–100 kW
            default                  -> 50.0;
        };
    }

    private double applyNoiseAndAnomalies(double baseValue, String type, String sensorName) {
        double noiseFactor = 1.0 + ((random.nextDouble() * 2 * noisePercentage) - noisePercentage) / 100.0;
        double value = baseValue * noiseFactor;

        if (random.nextDouble() < anomalyRate) {
            log.info("[SIMULATOR] Anomali injekte ediliyor: {}", sensorName);
            boolean spikeUp = random.nextBoolean();
            value = switch (type) {
                case "TEMPERATURE"       -> spikeUp ? 52.0 : 10.0;
                case "HUMIDITY"          -> spikeUp ? 88.0 : 45.0;
                case "VIBRATION"         -> spikeUp ? 5.5  : 0.0;
                case "THREAD_TENSION"    -> spikeUp ? 220.0 : 55.0;
                case "RPM"               -> spikeUp ? 820.0 : 280.0;
                case "POWER_CONSUMPTION" -> spikeUp ? 145.0 : 2.0;
                default                  -> spikeUp ? value * 2.0 : value * 0.5;
            };
        }

        return Math.round(value * 100.0) / 100.0;
    }

    private void submitReading(Long sensorId, double value) {
        try {
            String submitUrl = getApiBaseUrl() + "/" + sensorId + "/readings";
            Map<String, Object> body = Map.of("value", value, "timestamp", Instant.now().toString());
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, authHeaders());
            restTemplate.postForEntity(submitUrl, entity, Void.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("[SIMULATOR] Token expired on submit, re-authenticating...");
            cachedToken.set(null);
            authenticate();
        } catch (Exception e) {
            log.debug("Failed to submit reading for sensor {}: {}", sensorId, e.getMessage());
        }
    }

    public static class ApiResponse {
        private boolean success;
        private Object data;

        public boolean isSuccess() { return success; }
        public void setSuccess(boolean success) { this.success = success; }
        public Object getData() { return data; }
        public void setData(Object data) { this.data = data; }
    }

    public record LoginResponse(boolean success, TokenData data) {}
    public record TokenData(String token, String tokenType, long expiresIn) {}
}
