# Course catalog (M2) and reviews (M5)

Two Spring Boot apps on the same stack as the platform servers: Java 21, Spring Boot 3.5.6, Spring Cloud 2025.0.0.
Each has its own MySQL schema and login. They talk to other services only through Kafka, register with Eureka, and
can read settings from the config server.

| | course-catalog-service (M2) | review-service (M5) |
|---|---|---|
| Port | 8082 | 8085 |
| Eureka name | `course-catalog-service` | `review-service` |
| Schema and login | `catalog_db` / `catalog_user` | `review_db` / `review_user` |
| Does | courses, categories, search, lifecycle, AI description drafts, saga course check | reviews, ratings, moderation |
| Swagger | http://localhost:8082/swagger-ui.html | http://localhost:8085/swagger-ui.html |

More docs: [decisions](../docs/ADR/M2-M5-decisions.md), [runbook](../docs/RUNBOOKS/course-catalog-and-review.md),
[demo](../docs/demo/m2-m5.md), [P2 comparison](../docs/characterization/course-and-review.md).

## Run on your own machine

You need Java 21 and Docker. From the repo root:

```bash
docker compose -f services/dev/compose.yml up -d --wait    # MySQL 8.4 and Kafka

# in two terminals
cd services/course-catalog-service && SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
cd services/review-service && SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run

services/dev/try-it.sh                                      # prints ok for each step
```

`dev/token.sh` makes login tokens in place of M1, and `dev/pretend-m4.sh` sends the messages M4 would send. To call
the API from Swagger, paste a token as `Authorization: Bearer <token>`. Without Eureka running the services log a
warning now and then and carry on.

## Run with the team stack

`infrastructure/docker/docker-compose.yml` runs both services with everything else. Copy `.env.example` to
`.env` in that folder and fill it in, then:

```bash
cd infrastructure/docker
docker compose up --build
```

Each service gets its own database and login from `infrastructure/docker/mysql/init/01-create-databases.sh`.
Add `-f docker-compose.observability.yml` to have Prometheus, Grafana and Tempo watch them as well.

**Gateway routes.** The frontend calls `/api/v1/...` and the gateway sends each path to its service. Reviews
are matched before the catalog, because `/api/v1/courses/**` would otherwise catch
`/api/v1/courses/7/reviews`. The older `/api/catalog/...` and `/api/review/...` prefixes still work too:
both services map `/catalog/...` and `/review/...` to `/api/v1/...` themselves.

## Test

```bash
cd services/course-catalog-service && ./mvnw verify    # same for review-service
```

The build fails if a test fails, if line or branch coverage drops below 95%, if the API stops matching
`contracts/openapi/<catalog|review>/openapi.json`, or if an event stops matching its schema in `contracts/events/`.
After a deliberate API change, refresh the file with `./mvnw test -Dtest=ApiContractTest -Dcontract.update=true`
and tell whoever calls that endpoint.

The tests start a real MySQL 8.4 in Docker. To use your own MySQL instead, set `TEST_DB_URL`, `TEST_DB_USERNAME`
and `TEST_DB_PASSWORD`. That schema gets emptied.

P2's own course and review API tests are ported here as `P2CourseParityTest` and `P2ReviewParityTest`.

## GitHub Actions (M1 and M5)

| Workflow | Runs when | Does |
|---|---|---|
| `backend-ci.yml` | called by a service workflow | tests, coverage, contract checks, image tagged with the commit, Trivy image scan |
| `course-catalog-service.yml`, `review-service.yml` | that service or `contracts/` changes | calls `backend-ci.yml`; other services copy one and change the folder name |
| `contract-validation.yml` | `contracts/` changes | checks schemas and OpenAPI files, blocks breaking API changes |
| `frontend-ci.yml` | `frontend/` changes | install, lint, build |
| `security-scan.yml` | every PR, main, weekly | gitleaks, Trivy dependency scan, CodeQL |

`.github/pull_request_template.md` has Siva's independence checklist.

## Events

Every message uses the envelope `eventId, eventType, schemaVersion, occurredAt, traceId, payload`, plus a
`traceparent` Kafka header so the consumer's work joins the same trace. A message can arrive twice.

What we send:

| Topic | Event | Payload |
|---|---|---|
| `course.events` | `CoursePublished`, `CourseArchived`, `CourseUpdated` (also sent when a course is created) | `courseId, title, trainerId` |
| `enrollment.events` | `CourseValidated`, `CourseRejected` | `sagaId, enrollmentId, courseId, reason` |
| `review.events` | `ReviewCreated`, `ReviewUpdated`, `ReviewDeleted` | `reviewId, enrollmentId, learnerId, courseId, rating` |
| | `ReviewModerated` | `reviewId, learnerId, courseId, status, reason` |
| | `CourseRatingChanged` | `courseId, averageRating, reviewCount` |

User ids (`trainerId`, `learnerId`, `reviewerId`) are the UUIDs from `identity-service`, sent as strings. Course,
review and enrollment ids are numbers.

What we need from M4: `EnrollmentConfirmed`, `EnrollmentCompleted` and `EnrollmentCancelled` on
`enrollment.events` with `{enrollmentId, learnerId, courseId}`, and `ValidateCourse` on `enrollment.commands` with
`{sagaId, enrollmentId, courseId}`.

From M1: tokens signed with the shared `LMS_JWT_SECRET`, like P2's `JwtTokenProvider`, issuer `p2-lms`, claims
`sub` (the user's UUID), `email`, `roles`, and optionally `name`. A token whose `sub` is not a UUID gets 401.
Tokens from `identity-service` work as they are: it signs with the same shared secret (`JWT_SECRET` is read too)
using HS256, HS384 or HS512, and leaves out `iss`.
A token that does carry an issuer must say `p2-lms`. If identity ever publishes keys instead, set `JWKS_URI` (the
same setting content-service uses) and RS256 or ES256 tokens work as well.

## Rules

These follow P2 and the frontend.

- Logged out visitors can browse the catalogue, open a published course, and read its reviews and rating.
- A course goes draft, then published, then archived, and never back (Siva's P3-CS-001). Any other move is a 409.
  An archived course can't be edited.
- A trainer can't have two courses with the same title, ignoring case. `PUT` changes only the fields it sends.
- An unpublished course can be opened by its trainer, an admin, or an enrolled learner. Anyone else gets 403.
- Reviews need an admin's approval, and only approved ones count in the rating (one decimal). An edit sends a
  review back for approval. A rejected review is locked. The author or an admin can delete a review.

Not here on purpose: the lesson check before publishing, and module, lesson and progress numbers. Those belong to M3.

## AI description drafts

`POST /api/v1/courses/{id}/description/ai-draft` with an optional `{"notes": "..."}` returns a draft for the
trainer to edit and save. Nothing is saved by the AI. It is off by default and answers `503 AI_UNAVAILABLE`; set
`AI_PROVIDER=openai` to turn it on. It works with a local Ollama server. Calls go through a circuit breaker, a
timeout and a limit of 5 at once, and prompts are never logged.

## Sample data

Set `APP_SEED_ENABLED=true` and `APP_ENV` to `dev`, `test` or `stage`. Loading twice changes nothing. Dev has 5
courses from trainers 101 to 103 and reviews from learners 201 to 210 on course 1.

## Monitoring

Metrics at `/actuator/prometheus`, traces to Tempo, and the trace id in every log line, as in
`observability/README.md`. Both services are listed in `observability/prometheus/prometheus.yml`. Publish, archive
and moderation are written to the `AUDIT` log.

## Settings

| Variable | Default |
|---|---|
| `LMS_JWT_SECRET` (or `JWT_SECRET`) | required; must match identity-service; the `local` profile has a dev secret |
| `LMS_JWT_ISSUER` | `p2-lms` |
| `JWKS_URI` | unset; set it to also accept identity service tokens |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` (or `DB_URL`, `DB_USERNAME` or `DB_USER`, `DB_PASSWORD`) | the MySQL in `dev/compose.yml` |
| `KAFKA_BOOTSTRAP_SERVERS` (or `KAFKA_BOOTSTRAP`) | `localhost:9092` |
| `EUREKA_CLIENT_SERVICE_URL_DEFAULTZONE` | `http://localhost:8761/eureka/` |
| `SPRING_CONFIG_IMPORT` | unset; compose sets `optional:configserver:http://config-server:8888` |
| `OTLP_TRACES_ENDPOINT` | `http://localhost:4318/v1/traces` |
| `PORT` (or `SERVER_PORT`) | `8082` or `8085` |
| `AI_PROVIDER` | `none`; `openai` turns drafts on |
| `AI_BASE_URL`, `AI_API_KEY`, `AI_MODEL`, `AI_TIMEOUT` | `http://localhost:11434`, `local`, `llama3.2`, `20s` |
