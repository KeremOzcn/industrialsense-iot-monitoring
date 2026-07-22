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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

@Component
@ConditionalOnProperty(name = "sensor.simulator.enabled", havingValue = "true", matchIfMissing = true)
public class SensorDataGenerator {

    private static final Logger log = LoggerFactory.getLogger(SensorDataGenerator.class);

    /**
     * The sensor list rarely changes, so it's cached and refreshed on this interval
     * instead of being re-fetched every tick — combined with submitting all readings
     * in one bulk call, this keeps the simulator's request volume (2 requests per
     * tick regardless of sensor count) well under the per-client rate limit even
     * as the sensor count grows.
     */
    private static final long SENSOR_LIST_REFRESH_MS = 60_000;

    private final RestTemplate restTemplate;
    private final Random random = new Random();
    private final AtomicReference<String> cachedToken = new AtomicReference<>();
    private final AtomicReference<List<Map<String, Object>>> cachedSensors = new AtomicReference<>();
    private volatile long lastSensorListFetchMs = 0L;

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
    public void generateData() {
        try {
            List<Map<String, Object>> sensors = getSensorsCached();
            if (sensors == null || sensors.isEmpty()) {
                return;
            }

            List<BulkReadingItem> readings = new ArrayList<>();
            for (Map<String, Object> sensor : sensors) {
                Long id = ((Number) sensor.get("id")).longValue();
                String type = (String) sensor.get("type");
                String name = (String) sensor.get("name");

                double baseValue = getBaseValueForType(type);
                double finalValue = applyNoiseAndAnomalies(baseValue, type, name);
                readings.add(new BulkReadingItem(id, finalValue, Instant.now().toString()));
            }

            submitBulkReadings(readings);

        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("[SIMULATOR] Token expired, re-authenticating...");
            cachedToken.set(null);
            authenticate();
        } catch (Exception e) {
            log.warn("Simulator failed to communicate with API", e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> getSensorsCached() {
        List<Map<String, Object>> cached = cachedSensors.get();
        long now = System.currentTimeMillis();
        if (cached != null && (now - lastSensorListFetchMs) < SENSOR_LIST_REFRESH_MS) {
            return cached;
        }

        String url = getApiBaseUrl();
        HttpEntity<Void> entity = new HttpEntity<>(authHeaders());
        ResponseEntity<ApiResponse> response = restTemplate.exchange(url, HttpMethod.GET, entity, ApiResponse.class);

        ApiResponse body = response.getBody();
        if (body == null || !body.isSuccess()) {
            return cached;
        }

        // getAllSensors returns a Page — extract the "content" list
        Map<String, Object> page = (Map<String, Object>) body.getData();
        if (page == null) {
            return cached;
        }

        List<Map<String, Object>> sensors = (List<Map<String, Object>>) page.get("content");
        if (sensors != null) {
            cachedSensors.set(sensors);
            lastSensorListFetchMs = now;
            return sensors;
        }
        return cached;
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
                // Tuned to be clearly anomalous but still physically plausible,
                // so the demo looks like a real industrial sensor rather than a broken one.
                case "TEMPERATURE"       -> spikeUp ? 42.0 : 15.0;
                case "HUMIDITY"          -> spikeUp ? 82.0 : 35.0;
                case "VIBRATION"         -> spikeUp ? 3.5  : 0.1;
                case "THREAD_TENSION"    -> spikeUp ? 200.0 : 70.0;
                case "RPM"               -> spikeUp ? 750.0 : 320.0;
                case "POWER_CONSUMPTION" -> spikeUp ? 130.0 : 10.0;
                default                  -> spikeUp ? value * 2.0 : value * 0.5;
            };
        }

        return Math.round(value * 100.0) / 100.0;
    }

    private void submitBulkReadings(List<BulkReadingItem> readings) {
        try {
            String submitUrl = getApiBaseUrl() + "/readings/bulk";
            HttpEntity<BulkSubmissionRequest> entity =
                    new HttpEntity<>(new BulkSubmissionRequest(readings), authHeaders());
            restTemplate.postForEntity(submitUrl, entity, Void.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("[SIMULATOR] Token expired on bulk submit, re-authenticating...");
            cachedToken.set(null);
            authenticate();
        } catch (Exception e) {
            log.debug("Failed to submit bulk readings: {}", e.getMessage());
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
    public record BulkReadingItem(Long sensorId, double value, String timestamp) {}
    public record BulkSubmissionRequest(List<BulkReadingItem> readings) {}
}
