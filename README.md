# IndustrialSense

**Real-time IoT sensor monitoring and anomaly detection system — adapted for textile weaving factory environments.**

A production-grade Spring Boot application that ingests live sensor data from factory floor equipment (looms, spindles, power systems), runs configurable rule-based anomaly detection, and exposes a secured REST API. An embedded AI predictor uses Z-score analysis to forecast future anomalies before they cause downtime.

---

## Architecture

```
┌──────────────────────────────────────────────────────────────┐
│                     Client / Swagger UI                      │
└─────────────────────────┬────────────────────────────────────┘
                          │ HTTP  (JWT Bearer)
┌─────────────────────────▼────────────────────────────────────┐
│             sensor-api  (Spring Boot 3.5 / Java 25)          │
│                                                              │
│  ┌─────────────┐  ┌───────────────────┐  ┌───────────────┐   │
│  │ Auth Layer  │  │  REST Controllers │  │  Rate Limit   │   │
│  │ JWT / BCrypt│  │  /api/sensors     │  │  Bucket4j +   │   │
│  └─────────────┘  │  /api/anomalies   │  │  Caffeine     │   │
│                   │  /api/auth        │  └───────────────┘   │
│                   └────────┬──────────┘                      │
│                            │                                 │
│  ┌─────────────────────────▼──────────────────────────────┐  │
│  │                    Service Layer                       │  │
│  │  SensorService  │  SensorReadingService                │  │
│  │  AnomalyDetectionService  │  AIPredictionService       │  │
│  │  (rule engine)              (async WebClient)          │  │
│  └─────────────────────────┬──────────────────────────────┘  │
│                            │                                 │
│  ┌─────────────────────────▼──────────────────────────────┐  │
│  │          Persistence  (Spring Data JPA + Flyway)       │  │
│  └─────────────────────────┬──────────────────────────────┘  │
└────────────────────────────┼─────────────────────────────────┘
                             │
         ┌───────────────────┼──────────────────┐
         │                   │                  │
┌────────▼──────┐  ┌─────────▼──────┐  ┌────────▼──────────┐
│ PostgreSQL 15 │  │   Redis 7      │  │ anomaly-predictor │
│ (primary DB)  │  │ (response      │  │ FastAPI / Python  │
│               │  │  cache)        │  │ Z-score model     │
└───────────────┘  └────────────────┘  └───────────────────┘
         ▲
┌────────┴─────────────────────────────────────────────────┐
│        sensor-simulator  (Spring Boot, embedded)         │
│  Generates realistic readings every 5 s with ±5% noise   │
│  and configurable anomaly injection (default: 10%)       │
└──────────────────────────────────────────────────────────┘
```

---

## Sensor Types (Weaving Factory Domain)

| Type | Unit | Normal Range | Anomaly Thresholds |
|---|---|---|---|
| `TEMPERATURE` | °C | 22 – 38 | < 10 or > 52 |
| `HUMIDITY` | %RH | 58 – 76 | < 45 or > 88 |
| `VIBRATION` | mm/s | 0.3 – 2.1 | < 0 or > 5.5 |
| `THREAD_TENSION` | cN | 90 – 170 | < 55 or > 220 |
| `RPM` | rpm | 380 – 710 | < 280 or > 820 |
| `POWER_CONSUMPTION` | kW | 30 – 100 | < 2 or > 145 |

---

## Technology Stack

| Layer | Technology |
|---|---|
| Language | Java 25 |
| Framework | Spring Boot 3.5.16 |
| Security | Spring Security 6, JJWT 0.12.6 (HMAC-SHA256) |
| Persistence | Spring Data JPA, Hibernate 6, Flyway |
| Database | PostgreSQL 15 (prod) / H2 in-memory (dev/test) |
| Cache | Redis 7 + Spring Cache |
| Rate Limiting | Bucket4j + Caffeine (bounded, 10 k clients) |
| HTTP Client | Spring WebFlux WebClient (non-blocking) |
| Build | Maven 3 — multi-module |
| API Docs | SpringDoc OpenAPI 3 / Swagger UI |
| AI Predictor | FastAPI + NumPy (Z-score, Python 3.11) |
| Testing | JUnit 5, Mockito, AssertJ, Spring Boot Test |
| Containerization | Docker, Docker Compose |

---

## Quick Start

### Option 1 — Docker Compose (recommended)

Starts PostgreSQL, Redis, and the AI predictor. Run the Spring Boot app alongside.

```bash
# Clone
git clone <repo-url> && cd JavaProject

# Set required secrets
export APP_JWT_SECRET="replace-with-a-256-bit-secret"
export ADMIN_USERNAME="admin"
export ADMIN_PASSWORD="{bcrypt}\$2a\$10\$..."   # bcrypt hash

# Start infrastructure
docker compose up -d

# Run the API (production profile)
cd sensor-api
mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

- API: `http://localhost:8080`
- Swagger UI disabled in prod (re-enable via `springdoc.swagger-ui.enabled=true`)

### Option 2 — Development mode (no Docker)

Uses H2 in-memory database. Simulator auto-starts.

```bash
cd sensor-api
mvn spring-boot:run
```

- API: `http://localhost:8081`
- Swagger UI: `http://localhost:8081/swagger-ui.html`
- H2 Console: `http://localhost:8081/h2-console`
- Default credentials: `admin` / `admin123`

---

## Environment Variables (Production)

| Variable | Required | Description |
|---|---|---|
| `APP_JWT_SECRET` | Yes | HMAC-SHA256 signing key (≥ 256 bits) |
| `ADMIN_USERNAME` | Yes | Admin account username |
| `ADMIN_PASSWORD` | Yes | BCrypt-encoded admin password |
| `SPRING_DATASOURCE_URL` | Yes | PostgreSQL JDBC URL |
| `SPRING_DATASOURCE_USERNAME` | Yes | Database username |
| `SPRING_DATASOURCE_PASSWORD` | Yes | Database password |
| `SPRING_REDIS_HOST` | Yes | Redis hostname |
| `AI_PREDICTOR_URL` | No | AI predictor base URL (default: `http://localhost:8000`) |

---

## API Reference

All endpoints require `Authorization: Bearer <token>` except `/api/auth/login`.

### Authentication

```
POST /api/auth/login
```

```json
// Request
{ "username": "admin", "password": "admin123" }

// Response
{
  "success": true,
  "data": {
    "token": "eyJ...",
    "tokenType": "Bearer",
    "expiresIn": 86400
  }
}
```

### Sensors

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/sensors` | Register a sensor |
| `GET` | `/api/sensors?page=0&size=50` | List all sensors (paginated) |
| `GET` | `/api/sensors/{id}` | Get sensor by ID |

**Register example:**
```json
{
  "name": "VIBR-LOOM-01",
  "type": "VIBRATION",
  "location": "Weaving Hall A",
  "unit": "mm/s"
}
```

### Readings

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/sensors/{id}/readings` | Submit a reading |
| `GET` | `/api/sensors/{id}/readings` | Get readings (paginated, newest first) |
| `GET` | `/api/sensors/{id}/readings?anomalyOnly=true` | Anomalous readings only |

**Submit example:**
```json
{ "value": 4.8 }
```

### Anomalies

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/anomalies` | All anomalies across all sensors (paginated) |

All responses use a consistent envelope:
```json
{ "success": true, "data": { ... }, "error": null }
```

---

## Anomaly Detection Pipeline

When a reading is submitted, two engines run:

1. **Rule Engine** (`AnomalyDetectionService`) — synchronous, in-transaction.
   Loads all `AnomalyRule` records for the sensor and checks each threshold. If any rule is breached (`value < minThreshold` or `value > maxThreshold`), the reading is persisted with `isAnomaly = true`.

2. **AI Predictor** (`AIPredictionService`) — asynchronous, non-blocking.
   After the reading is saved, the last 20 readings are sent to the FastAPI Z-score service via WebClient. If `|Z-score| ≥ 3.0` (3-sigma rule), a predictive anomaly is flagged. This does not block the HTTP response.

---

## Running Tests

```bash
cd sensor-api
mvn test
```

**17 tests — 0 failures:**

| Suite | Tests | Type |
|---|---|---|
| `AnomalyDetectionServiceTest` | 10 — boundary, multi-rule, null-safety | Unit |
| `SensorIntegrationTest` | 6 — full HTTP, real Spring context, H2 | Integration |
| `IndustrialSenseApplicationTests` | 1 — context load | Smoke |

---

## Project Structure

```
JavaProject/
├── pom.xml                          # Root parent POM
├── docker-compose.yml               # PostgreSQL + Redis + predictor
├── sensor-api/                      # Main Spring Boot application
│   └── src/
│       ├── main/java/com/industrialsense/
│       │   ├── controller/          # REST controllers (Auth, Sensor, Anomaly)
│       │   ├── service/             # Business logic
│       │   ├── model/               # JPA entities
│       │   ├── dto/                 # Request / response Java records
│       │   ├── repository/          # Spring Data JPA repositories
│       │   ├── security/            # JWT provider, auth filter, SecurityConfig
│       │   ├── config/              # CORS, cache, OpenAPI, properties
│       │   └── filter/              # RateLimitFilter, RequestLoggingFilter
│       └── test/java/com/industrialsense/
│           ├── SensorIntegrationTest.java
│           └── service/AnomalyDetectionServiceTest.java
├── sensor-simulator/                # Embedded scheduled data generator
│   └── src/main/java/.../simulator/
│       └── SensorDataGenerator.java
└── anomaly-predictor/               # Python AI microservice
    ├── main.py                      # Z-score prediction endpoint (FastAPI)
    ├── requirements.txt
    └── Dockerfile
```

---

## Security Design

- JWT authentication (HMAC-SHA256, RFC 6750 compliant — `expiresIn` in seconds)
- BCrypt password hashing
- Rate limiting: 20 req / 10 s per IP — Bucket4j with Caffeine-backed bounded cache (max 10 k entries, 2 min TTL)
- CRLF injection prevention on all logged request URIs
- Bean Validation on all request DTOs (`@NotBlank`, `@NotNull`, `@Size`, `@Pattern`)
- `X-Forwarded-For` not trusted — client IP resolved from `remoteAddr` only
- Production profile disables Swagger UI and H2 console
- Wildcard CORS restricted to `@Profile("!prod")`
- No hardcoded secrets — all credentials sourced from environment at startup; `@NotBlank` validation fails fast if unset

---

## License

MIT
