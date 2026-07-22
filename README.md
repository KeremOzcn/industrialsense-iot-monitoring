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
│                   │  /api/alerts      │  └───────────────┘   │
│                   │  /api/auth        │                      │
│                   └────────┬──────────┘                      │
│                            │                                 │
│  ┌─────────────────────────▼──────────────────────────────┐  │
│  │                    Service Layer                       │  │
│  │  SensorService  │  SensorReadingService                │  │
│  │  AnomalyDetectionService  │  AIPredictionService       │  │
│  │  (rule engine)              (async WebClient)          │  │
│  │  EmailAlertService (async, template-based alerts)      │  │
│  └─────────────────────────┬──────────────────────────────┘  │
│                            │                                 │
│  ┌─────────────────────────▼──────────────────────────────┐  │
│  │          Persistence  (Spring Data JPA + Flyway)       │  │
│  └─────────────────────────┬──────────────────────────────┘  │
└────────────────────────────┼─────────────────────────────────┘
                             │
         ┌───────────────────┼──────────────────┬─────────────┐
         │                   │                  │             │
┌────────▼──────┐  ┌─────────▼──────┐  ┌────────▼──────────┐ ┌▼──────────┐
│ PostgreSQL 15 │  │   Redis 7      │  │ anomaly-predictor │ │  SMTP     │
│ (dev + prod)  │  │ (response      │  │ FastAPI / Python  │ │ MailHog   │
│               │  │  cache)        │  │ Z-score model     │ │ (dev) /   │
└───────────────┘  └────────────────┘  └───────────────────┘ │ real (prod)│
         ▲                                                    └───────────┘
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
| `FABRIC_LENGTH` | m | 0 – 10 000 | depends on target |

*Default simulator settings: 30 s interval, 2 % anomaly injection, 2 % noise — tuned for realistic, low-frequency anomalies.*

## Technology Stack

| Layer | Technology |
|---|---|
| Language | Java 25 |
| Framework | Spring Boot 3.5.16 |
| Security | Spring Security 6, JJWT 0.12.6 (HMAC-SHA256) |
| Persistence | Spring Data JPA, Hibernate 6, Flyway |
| Database | PostgreSQL 15 (dev + prod, via docker-compose) / H2 (test profile only) |
| Cache | Redis 7 + Spring Cache |
| Rate Limiting | Bucket4j + Caffeine (bounded, 10 k clients) |
| HTTP Client | Spring WebFlux WebClient (non-blocking) |
| Email Alerts | Spring Mail (SMTP), async delivery, MailHog for local dev |
| Build | Maven 3 — multi-module |
| API Docs | SpringDoc OpenAPI 3 / Swagger UI |
| AI Predictor | FastAPI + NumPy (Z-score, Python 3.11) |
| Testing | JUnit 5, Mockito, AssertJ, Spring Boot Test |
| Containerization | Docker, Docker Compose |

---

## Quick Start

Both dev and prod profiles run on PostgreSQL — start the infrastructure with
Docker Compose first (PostgreSQL, Redis, the AI predictor, and MailHog for
local email testing).

```bash
git clone <repo-url> && cd JavaProject
docker compose up -d
```

### Option 1 — Development mode

```bash
cd sensor-api
mvn spring-boot:run
```

- API: `http://localhost:8081`
- Swagger UI: `http://localhost:8081/swagger-ui.html`
- Default credentials: `admin` / `admin123`
- Alert emails land in MailHog's web UI: `http://localhost:8025` (no real SMTP needed)

### Option 2 — Production profile

```bash
# Set required secrets
export APP_JWT_SECRET="replace-with-a-256-bit-secret"
export ADMIN_USERNAME="admin"
export ADMIN_PASSWORD="{bcrypt}\$2a\$10\$..."   # bcrypt hash
export SMTP_HOST="smtp.your-provider.com"
export SMTP_USERNAME="..."
export SMTP_PASSWORD="..."
export ALERT_FROM_EMAIL="alerts@your-domain.com"
export ALERT_RECIPIENTS="ops@your-domain.com,oncall@your-domain.com"

cd sensor-api
mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

- API: `http://localhost:8080`
- Swagger UI disabled in prod (re-enable via `springdoc.swagger-ui.enabled=true`)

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
| `SMTP_HOST` | Yes | SMTP server hostname |
| `SMTP_PORT` | No | SMTP port (default: `587`) |
| `SMTP_USERNAME` / `SMTP_PASSWORD` | Yes | SMTP credentials |
| `ALERT_FROM_EMAIL` | Yes* | Sender address for anomaly alert emails |
| `ALERT_RECIPIENTS` | Yes* | Comma-separated recipient list (e.g. `ops@x.com,oncall@x.com`) |
| `ALERT_COOLDOWN_MINUTES` | No | Minimum minutes between alerts for the same sensor (default: `60`) |
| `ALERTS_ENABLED` | No | Master on/off switch for email alerts (default: `true`) |

*If unset, alerting is skipped with a warning rather than failing startup — the rest of the API keeps working.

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

### Alerts

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/alerts` | Anomaly alert email audit trail — sent/failed, most recent first (paginated) |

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
   After the reading is saved, the last 20 readings are sent to the FastAPI Z-score service via WebClient. If `|Z-score| ≥ 4.0`, a predictive anomaly is flagged. This does not block the HTTP response.

---

## Anomaly Email Alerts

When either engine flags an anomaly, `EmailAlertService` raises an alert:

- **Template-based, not LLM-generated** — the message is composed deterministically from the sensor, severity, breached threshold (or Z-score), and a sensor-type-specific recommended action (e.g. vibration → "inspect bearing wear and shaft alignment"). No external AI API, key, or cost.
- **Async** (`@Async` on a dedicated bounded thread pool) — a slow or unreachable SMTP server never delays the reading-submission response.
- **Cooldown per sensor** (default 60 min, `ALERT_COOLDOWN_MINUTES`) — prevents flooding recipients while a sensor stays in a sustained anomalous state.
- **Critical deviation bypass** — HIGH severity rule-engine alerts that exceed 60% of the expected range bypass the cooldown and get a "CRITICAL HIGH" subject prefix.
- **Full audit trail** — every attempt (sent or failed) is recorded in the `anomaly_alerts` table and readable via `GET /api/alerts`, regardless of delivery outcome.
- **Local dev**: emails go to MailHog (`http://localhost:8025`) — no real mailbox needed. **Prod**: any SMTP provider via `SMTP_*` env vars.

---

## Running Tests

```bash
cd sensor-api
mvn test
```

**58 tests — 0 failures:**

| Suite | Tests | Type |
|---|---|---|
| `AnomalyDetectionServiceTest` | 10 — boundary, multi-rule, null-safety | Unit |
| `EmailAlertServiceTest` | 9 — send/fail/cooldown/disabled/no-recipients/critical-deviation | Unit |
| `AIPredictionServiceTest` | 3 — insufficient readings, predictor call, no readings | Unit |
| `SensorReadingServiceTest` | 10 — submit/bulk/overview | Unit |
| `SensorServiceTest` | 9 — CRUD/rules | Unit |
| `GlobalExceptionHandlerTest` | 4 — exception handlers | Unit |
| `DtoMappingTest` | 6 — DTO mapping / ApiResponse | Unit |
| `SensorIntegrationTest` | 6 — full HTTP, real Spring context, H2 | Integration |
| `IndustrialSenseApplicationTests` | 1 — context load | Smoke |

Alerts are disabled in the `test` profile (`application-test.yml`) — tests assert on the detection pipeline, not on real email delivery.

---

## Physical Meter Integration (Serial Port)

A skeleton gateway for connecting a real fabric-length meter via RS232 is
provided under `meter-gateway/`. It is **not started by default** so the stack
keeps running without a physical device.

The default configuration models a **BTSR IS3F/MTC** metric counter (yarn
meter-counter used on winding/copsing/texturing machines, connected through an
FTDI USB-RS232 adapter such as the Assmann DA-70156). The gateway expects the
meter to emit collected length in meters as a simple ASCII stream, e.g.
`MTC 123.45 m` or `M:123.45`.

### Preparing the meter

1. Copy the example configuration:
   ```bash
   cp meter-gateway/.env.example meter-gateway/.env
   ```
2. Edit `meter-gateway/.env`:
   - `SERIAL_PORT` — e.g. `COM1` (Windows), `/dev/ttyUSB0` (Linux), `/dev/tty.usbserial-*` (macOS)
   - `SERIAL_BAUD`, `SERIAL_PARITY`, `SERIAL_STOPBITS` — must match the meter
   - `SENSOR_NAME`, `SENSOR_TYPE`, `SENSOR_LOCATION`, `SENSOR_UNIT`
   - `POLL_INTERVAL_SECONDS` — how often to read/forward (use `0` for event-driven)
3. Update `parse_meter_value()` in `meter-gateway/gateway.py` once the meter's
   output format is known.

### Running with the meter

```bash
docker compose --profile meter up -d
```

The gateway authenticates with `sensor-api`, auto-registers the sensor if
`SENSOR_ID` is empty, and forwards each parsed value to
`POST /api/sensors/{id}/readings`.

---

## Project Structure

```
JavaProject/
├── pom.xml                          # Root parent POM
├── docker-compose.yml               # PostgreSQL + Redis + predictor + MailHog
├── sensor-api/                      # Main Spring Boot application
│   └── src/
│       ├── main/java/com/industrialsense/
│       │   ├── controller/          # REST controllers (Auth, Sensor, Anomaly, Alert)
│       │   ├── service/             # Business logic (incl. EmailAlertService)
│       │   ├── model/               # JPA entities (incl. AnomalyAlert)
│       │   ├── dto/                 # Request / response Java records
│       │   ├── repository/          # Spring Data JPA repositories
│       │   ├── security/            # JWT provider, auth filter, SecurityConfig
│       │   ├── config/              # CORS, cache, OpenAPI, alert/async properties
│       │   └── filter/              # RateLimitFilter, RequestLoggingFilter
│       ├── main/resources/db/migration/
│       │   ├── V1__initial_schema.sql
│       │   └── V2__anomaly_alerts.sql
│       └── test/java/com/industrialsense/
│           ├── SensorIntegrationTest.java
│           └── service/
│               ├── AnomalyDetectionServiceTest.java
│               └── EmailAlertServiceTest.java
├── sensor-simulator/                # Embedded scheduled data generator
│   └── src/main/java/.../simulator/
│       └── SensorDataGenerator.java
├── anomaly-predictor/               # Python AI microservice
│   ├── main.py                      # Z-score prediction endpoint (FastAPI)
│   ├── requirements.txt
│   └── Dockerfile
└── meter-gateway/                   # Physical serial-port meter integration (optional)
    ├── gateway.py                   # Reads COM1 meter, forwards to sensor-api
    ├── requirements.txt
    ├── Dockerfile
    └── .env.example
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
