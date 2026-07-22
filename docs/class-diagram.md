# IndustrialSense Class Diagram

```mermaid
classDiagram
    direction TB

    %% Entities
    class Sensor {
        +Long id
        +String name
        +SensorType type
        +String location
        +String unit
        +Instant createdAt
    }

    class SensorReading {
        +Long id
        +Sensor sensor
        +Double value
        +Instant timestamp
        +Boolean isAnomaly
    }

    class AnomalyRule {
        +Long id
        +Sensor sensor
        +Double minThreshold
        +Double maxThreshold
        +Severity severity
    }

    class AnomalyAlert {
        +Long id
        +Sensor sensor
        +Long sensorReadingId
        +Severity severity
        +AlertSource source
        +String recipientEmail
        +String subject
        +String message
        +AlertStatus status
        +Instant createdAt
    }

    %% Enums
    class SensorType {
        <<enumeration>>
        TEMPERATURE
        HUMIDITY
        VIBRATION
        THREAD_TENSION
        RPM
        POWER_CONSUMPTION
    }

    class Severity {
        <<enumeration>>
        LOW
        MEDIUM
        HIGH
    }

    class AlertSource {
        <<enumeration>>
        RULE_ENGINE
        AI_PREDICTOR
    }

    class AlertStatus {
        <<enumeration>>
        SENT
        FAILED
    }

    %% Repositories
    class SensorRepository {
        <<interface>>
        +existsByName(String)
    }

    class SensorReadingRepository {
        <<interface>>
        +findTop20BySensorIdOrderByTimestampDesc(Long)
        +findTopBySensorIdOrderByTimestampDesc(Long)
        +findBySensorIdOrderByTimestampDesc(Long, Pageable)
        +findBySensorIdAndIsAnomalyOrderByTimestampDesc(Long, Boolean, Pageable)
        +findByIsAnomalyTrueOrderByTimestampDesc(Pageable)
    }

    class AnomalyRuleRepository {
        <<interface>>
        +findBySensorId(Long)
    }

    class AnomalyAlertRepository {
        <<interface>>
        +findTopBySensorIdOrderByCreatedAtDesc(Long)
        +findAllByOrderByCreatedAtDesc(Pageable)
    }

    %% Services
    class SensorService {
        +registerSensor(SensorRegistrationRequest)
        +getAllSensors(Pageable)
        +getSensorById(Long)
        +getRulesForSensor(Long)
        +createRule(Long, AnomalyRuleRequest)
        +deleteRule(Long, Long)
    }

    class SensorReadingService {
        +submitReading(Long, ReadingSubmissionRequest)
        +submitBulkReadings(List~BulkReadingItem~)
        +getReadings(Long, Boolean, Pageable)
        +getAllAnomalies(Pageable)
        +getSensorsOverview()
    }

    class AnomalyDetectionService {
        +evaluateReading(SensorReading)
    }

    class AIPredictionService {
        +predictFutureAnomalyAsync(Long)
    }

    class EmailAlertService {
        +sendRuleBasedAlertAsync(...)
        +sendAiPredictedAlertAsync(...)
        +getAlerts(Pageable)
    }

    %% Controllers
    class SensorController {
        +registerSensor(...)
        +getAllSensors(...)
        +getSensorById(...)
        +submitReading(...)
        +submitBulkReadings(...)
        +getReadings(...)
        +getSensorsOverview(...)
    }

    class AnomalyController {
        +getAllAnomalies(...)
    }

    class AlertController {
        +getAlerts(...)
    }

    class AuthController {
        +login(LoginRequest)
    }

    %% Security
    class SecurityConfig {
        +userDetailsService()
        +passwordEncoder()
        +authenticationManager(...)
        +jwtAuthenticationFilter(...)
        +filterChain(...)
    }

    class JwtTokenProvider {
        +generateToken(String)
        +getUsername(String)
        +validateToken(String)
    }

    class JwtAuthenticationFilter {
        +doFilterInternal(...)
    }

    %% Config
    class AlertProperties {
        +boolean enabled
        +String fromAddress
        +List~String~ recipients
        +int cooldownMinutes
    }

    class AppSecurityProperties {
        +String adminUsername
        +String adminPassword
        +String jwtSecret
        +long jwtExpirationMs
    }

    class AiPredictorProperties {
        +String url
    }

    class AsyncConfig {
        +Executor taskExecutor()
    }

    class WebClientConfig {
        +WebClient predictorWebClient(...)
    }

    %% Relationships
    Sensor "1" --> "*" SensorReading : produces
    Sensor "1" --> "*" AnomalyRule : has
    Sensor "1" --> "*" AnomalyAlert : triggers

    Sensor --> SensorType : type
    AnomalyRule --> Severity : severity
    AnomalyAlert --> Severity : severity
    AnomalyAlert --> AlertSource : source
    AnomalyAlert --> AlertStatus : status

    SensorRepository --> Sensor : manages
    SensorReadingRepository --> SensorReading : manages
    AnomalyRuleRepository --> AnomalyRule : manages
    AnomalyAlertRepository --> AnomalyAlert : manages

    SensorService --> SensorRepository : uses
    SensorService --> AnomalyRuleRepository : uses

    SensorReadingService --> SensorService : uses
    SensorReadingService --> SensorReadingRepository : uses
    SensorReadingService --> AnomalyDetectionService : uses
    SensorReadingService --> AIPredictionService : uses
    SensorReadingService --> EmailAlertService : uses

    AnomalyDetectionService --> AnomalyRuleRepository : uses

    AIPredictionService --> SensorReadingRepository : uses
    AIPredictionService --> EmailAlertService : uses
    AIPredictionService --> WebClient : uses

    EmailAlertService --> SensorRepository : uses
    EmailAlertService --> AnomalyAlertRepository : uses
    EmailAlertService --> AlertProperties : uses
    EmailAlertService --> JavaMailSender : uses

    SensorController --> SensorService : uses
    SensorController --> SensorReadingService : uses
    AnomalyController --> SensorReadingService : uses
    AlertController --> EmailAlertService : uses
    AuthController --> JwtTokenProvider : uses

    SecurityConfig --> JwtTokenProvider : uses
    SecurityConfig --> AppSecurityProperties : uses
    JwtAuthenticationFilter --> JwtTokenProvider : uses
    JwtAuthenticationFilter --> UserDetailsService : uses

    WebClientConfig --> AiPredictorProperties : uses
```

## Notes

- This diagram focuses on the `sensor-api` module, which is the core of the product.
- `anomaly-predictor` (Python FastAPI) and `meter-gateway` (Python serial-port adapter) are external clients/services that communicate via HTTP.
- `sensor-simulator` is a demo-only module that generates synthetic readings and is not shown here.
