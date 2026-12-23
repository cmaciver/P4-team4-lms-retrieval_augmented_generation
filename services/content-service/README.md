# content-service (M3: Learning Content & Delivery)

Owns course modules, lessons, lesson progress and completion. Keeps local copies of courses and
enrolments from Kafka events, and publishes `LessonCompleted` / `CourseCompleted`.

Java 21, Spring Boot 3.5.x, MySQL 8.4 + Flyway, Kafka.

## Run locally
Needs JDK 21 and Docker Desktop.

```bash
cd services/content-service
docker compose -f docker-compose.local.yml up -d   # MySQL on localhost:3307, db content_db
./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # http://localhost:8083 (local = dev login secret)
```

- Health: <http://localhost:8083/actuator/health>
- Swagger UI: <http://localhost:8083/swagger-ui.html>
- Endpoints live under `/api/v1/...`. Through the gateway, `/api/content/...` reaches the same endpoints (`GatewayPathFilter`).

## Run with the team stack (Docker)
content-service runs as `content-service` in `infrastructure/docker/docker-compose.yml`, which gives it its database,
Kafka, Eureka address and the shared JWT secret. Through the gateway: `http://localhost:8080/api/content/...`.
Start the stack a few minutes before using it, so every service has registered with Eureka.

## Test
```bash
./mvnw verify   # unit + Testcontainers integration tests, contract checks, JaCoCo gate 95% line and branch
```
Docker must be running (Testcontainers starts MySQL and Kafka). Report: `target/site/jacoco/index.html`.

## Configuration
| Variable | Default | Purpose |
|---|---|---|
| `SERVER_PORT` | `8083` | HTTP port (placeholder) |
| `DB_URL` | `jdbc:mysql://localhost:3307/content_db` | Database |
| `DB_USER` / `DB_PASSWORD` | `content` / `content` | Database credentials (local only) |
| `KAFKA_BOOTSTRAP` | `localhost:9092` | Kafka brokers |
| `KAFKA_ENABLED` | `false` | Turn Kafka on: listeners, topic creation, outbox relay (`KAFKA_LISTENERS_ENABLED` still works) |
| `SAGA_INITIALIZE_PROGRESS_ENABLED` | `false` | Optional saga step: listen on `progress.commands` (still to decide with M4) |
| `LMS_JWT_SECRET` (or `JWT_SECRET`) | none (required; `local` profile has a dev value) | Shared secret for login tokens, same as identity-service and the other services (min 32 chars) |
| `LMS_JWT_ISSUER` | `p2-lms` | Expected token issuer (only checked when a token has one) |
| `JWKS_URI` | empty | identity-service public keys, if it signs with RS256/ES256 |

## For other services
- `GET /api/v1/lessons/{lessonId}/text`: a lesson's text for enrollment-assessment-service's AI quiz drafting.
  Call it with the trainer's own login token (course's trainer or admin only). Returns `text` (the lesson's
  body text, or its description if it has none), cut to 8,000 characters (`truncated` says if it was);
  `422 NO_LESSON_TEXT` if the lesson has neither.

## Kafka
Message shapes live in `contracts/events/` at the repo root (one JSON Schema per event type, `<EventType>.v1.schema.json`); that folder wins if it disagrees with the code. All ids are integers; only `eventId` is a UUID.

| Direction | Topic | Messages | Code |
|---|---|---|---|
| in | `course.events` | CoursePublished, CourseUpdated, CourseArchived → `course_ref` | `CourseEventsListener` → `CourseRefSync` |
| in | `enrollment.events` | EnrollmentConfirmed / Cancelled / Completed / Rejected → `enrolment_ref` | `EnrollmentEventsListener` → `EnrolmentRefSync` |
| in (optional) | `progress.commands` | InitializeProgress | `ProgressCommandsListener` → `ProgressInitialization` |
| out | `progress.events` | LessonCompleted, CourseCompleted | `ProgressEventPublisher` → outbox |
| out (optional) | `enrollment.events` | ProgressInitialized, ProgressInitializationFailed (saga replies, same topic course-catalog uses for its replies) | `ProgressInitialization` → outbox |

- **Sending:** never call Kafka directly. Call `ProgressEventPublisher` inside your `@Transactional` method;
  it saves the message in `outbox_event` with your change, and `OutboxRelay` sends it within about a second.
- **Receiving:** each listener only parses; the application service checks `processed_events` (skips duplicates)
  and applies the change in one transaction.
- **Failures:** 3 retries 1 s apart, then `<topic>.DLT`. Malformed messages go to the DLT straight away.

## Package layout (`com.syskan.lms.content`)
`api/` controllers + DTOs · `application/` use cases + transactions · `domain/` entities, enums, events ·
`infrastructure/` repositories, Kafka, outbox · `security/` JWT config · `config/` beans · `common/` errors, filters

## Logs, metrics, traces
Set up as in `observability/README.md`:
- **Logs:** JSON, one object per line, with `traceId` and `spanId` (Alloy ships them to Loki).
- **Metrics:** `/actuator/prometheus`, including response-time buckets for p95.
- **Traces:** sent to Tempo over OTLP. Kafka sends and receives carry the trace, and each event's `traceId` is the request's trace.

| Variable | Default | Purpose |
|---|---|---|
| `OTLP_TRACING_ENDPOINT` (or `OTLP_TRACES_ENDPOINT`) | `http://localhost:4318/v1/traces` | Tempo; in Docker `http://tempo:4318/v1/traces` |
| `TRACING_SAMPLING_PROBABILITY` | `1.0` | Share of requests traced (lower it in prod) |
