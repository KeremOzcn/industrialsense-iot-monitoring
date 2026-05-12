package com.industrialsense;

import com.industrialsense.dto.ReadingSubmissionRequest;
import com.industrialsense.dto.SensorRegistrationRequest;
import com.industrialsense.model.AnomalyRule;
import com.industrialsense.model.Sensor;
import com.industrialsense.model.SensorType;
import com.industrialsense.model.Severity;
import com.industrialsense.repository.AnomalyRuleRepository;
import com.industrialsense.repository.SensorReadingRepository;
import com.industrialsense.repository.SensorRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end integration tests for the REST API and Anomaly Detection Engine.
 * Uses a random port and an in-memory database to simulate real HTTP traffic.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test") // Disables the simulator to prevent test interference
class SensorIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private SensorRepository sensorRepository;

    @Autowired
    private SensorReadingRepository readingRepository;

    @Autowired
    private AnomalyRuleRepository ruleRepository;

    private Sensor testSensor;

    @BeforeEach
    @SuppressWarnings("null")
    void setup() {
        readingRepository.deleteAll();
        ruleRepository.deleteAll();
        sensorRepository.deleteAll();

        testSensor = sensorRepository.save(Sensor.builder()
                .name("IT-SENS-" + java.util.UUID.randomUUID().toString().substring(0, 8))
                .type(SensorType.VIBRATION)
                .location("Testing Lab")
                .unit("mm/s")
                .build());

        // Anomaly rule: normal range 10–50
        ruleRepository.save(AnomalyRule.builder()
                .sensor(testSensor)
                .minThreshold(10.0)
                .maxThreshold(50.0)
                .severity(Severity.HIGH)
                .build());
    }

    @Test
    @DisplayName("Should successfully register a new sensor")
    @SuppressWarnings("unchecked")
    void testRegisterSensor_Success() {
        String uniqueName = "NEW-" + java.util.UUID.randomUUID().toString().substring(0, 5);
        SensorRegistrationRequest request = new SensorRegistrationRequest(
                uniqueName, SensorType.TEMPERATURE, "Room 101", "C");

        ResponseEntity<Map> response = restTemplate.postForEntity("/api/sensors", request, Map.class);
        
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat((Boolean) response.getBody().get("success")).isTrue();
        
        Map<String, Object> data = (Map<String, Object>) response.getBody().get("data");
        assertThat(data.get("name")).isEqualTo(uniqueName);
        assertThat(data.get("location")).isEqualTo("Room 101");
    }

    @Test
    @DisplayName("Should list all registered sensors")
    @SuppressWarnings("unchecked")
    void testGetAllSensors() {
        ResponseEntity<Map> response = restTemplate.getForEntity("/api/sensors", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat((Boolean) body.get("success")).isTrue();

        // getAllSensors returns a Page; content is nested under the "content" key
        Map<String, Object> page = (Map<String, Object>) body.get("data");
        List<Map<String, Object>> sensors = (List<Map<String, Object>>) page.get("content");
        assertThat(sensors).hasSize(1);
        assertThat(sensors.get(0).get("name")).isEqualTo(testSensor.getName());
    }

    @Test
    @DisplayName("Should accept a normal reading and not flag it as an anomaly")
    @SuppressWarnings("unchecked")
    void testSubmitNormalReading() {
        ReadingSubmissionRequest request = new ReadingSubmissionRequest(30.0, null); // within 10-50 bounds

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/sensors/" + testSensor.getId() + "/readings", request, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map<String, Object> data = (Map<String, Object>) response.getBody().get("data");
        
        assertThat(data.get("value")).isEqualTo(30.0);
        assertThat((Boolean) data.get("isAnomaly")).isFalse();
    }

    @Test
    @DisplayName("Should detect an anomalous reading (above threshold) and flag it automatically")
    @SuppressWarnings("unchecked")
    void testSubmitAnomalousReading() {
        ReadingSubmissionRequest request = new ReadingSubmissionRequest(99.0, null); // above 50 limit

        ResponseEntity<Map> response = restTemplate.postForEntity(
                "/api/sensors/" + testSensor.getId() + "/readings", request, Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map<String, Object> data = (Map<String, Object>) response.getBody().get("data");
        
        assertThat(data.get("value")).isEqualTo(99.0);
        assertThat((Boolean) data.get("isAnomaly")).isTrue(); // Rule engine fired successfully
    }

    @Test
    @DisplayName("Should filter readings by anomaly correctly")
    @SuppressWarnings("unchecked")
    void testGetReadings_AnomalyOnlyFilter() {
        // Submit one normal and one anomalous reading
        restTemplate.postForEntity("/api/sensors/" + testSensor.getId() + "/readings", 
                createReadingRequest(30.0), Map.class);
        restTemplate.postForEntity("/api/sensors/" + testSensor.getId() + "/readings", 
                createReadingRequest(99.0), Map.class);

        // Fetch all readings
        ResponseEntity<Map> allResponse = restTemplate.getForEntity(
                "/api/sensors/" + testSensor.getId() + "/readings", Map.class);
        Map<String, Object> allPage = (Map<String, Object>) allResponse.getBody().get("data");
        List<?> allReadings = (List<?>) allPage.get("content");
        assertThat(allReadings).hasSize(2);

        // Fetch only anomalies
        ResponseEntity<Map> anomalyResponse = restTemplate.getForEntity(
                "/api/sensors/" + testSensor.getId() + "/readings?anomalyOnly=true", Map.class);
        Map<String, Object> anomalyPage = (Map<String, Object>) anomalyResponse.getBody().get("data");
        List<Map<String, Object>> anomalies = (List<Map<String, Object>>) anomalyPage.get("content");

        assertThat(anomalies).hasSize(1);
        assertThat(anomalies.get(0).get("value")).isEqualTo(99.0);
        assertThat((Boolean) anomalies.get(0).get("isAnomaly")).isTrue();
    }

    @Test
    @DisplayName("Should list all anomalies globally")
    @SuppressWarnings("unchecked")
    void testGetGlobalAnomalies() {
        // Submit anomaly (below 10)
        restTemplate.postForEntity("/api/sensors/" + testSensor.getId() + "/readings", 
                createReadingRequest(5.0), Map.class); 

        ResponseEntity<Map> response = restTemplate.getForEntity("/api/anomalies", Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> page = (Map<String, Object>) response.getBody().get("data");
        List<Map<String, Object>> anomalies = (List<Map<String, Object>>) page.get("content");

        assertThat(anomalies).hasSize(1);
        assertThat((Boolean) anomalies.get(0).get("isAnomaly")).isTrue();
    }

    private ReadingSubmissionRequest createReadingRequest(double value) {
        return new ReadingSubmissionRequest(value, null);
    }
}
