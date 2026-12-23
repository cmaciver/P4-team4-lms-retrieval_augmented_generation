# Enrollment & Assessment Service (M4)

## Overview

The Enrollment & Assessment Service is the M4 microservice of the Learning Management System (LMS).

It manages learner course enrollments, course assessments, questions, answer options, assessment attempts, and grading.

Enrollment and Assessment are combined into one independently deployable microservice. The service maintains its own database and communicates with other LMS microservices through REST APIs and asynchronous Kafka messaging.

## Responsibilities

### Enrollment Management
- Enroll learners in courses.
- Retrieve enrollment records.
- Retrieve individual enrollment details.
- Track enrollment statuses.
- Participate in the enrollment Saga workflow.

### Assessment Management
- Create assessments associated with course modules.
- Retrieve assessments for a course.
- Manage assessment questions.
- Manage answer options.

### Assessment Attempts
- Submit assessment attempts.
- Retrieve assessment attempt history.
- Calculate assessment scores.
- Enforce assessment attempt rules.
- Provide assessment results.

## Technology Stack

| Technology | Purpose |
|---|---|
| Java 21 | Programming language |
| Spring Boot 3.5.6 | Application framework |
| Spring Web | REST API endpoints |
| Spring Data JPA | Database persistence |
| MySQL 8.4 | Relational database |
| Flyway | Database migrations |
| Apache Kafka | Asynchronous messaging |
| Spring Cloud Netflix Eureka | Service discovery |
| Spring Security | JWT authentication |
| Spring Boot Actuator | Health and monitoring |
| Prometheus | Metrics collection |
| Docker | Containerization |
| Maven | Dependency management and builds |

## Architecture

The service follows a layered architecture:

- **API:** REST controllers and request/response DTOs.
- **Application:** Business logic and application services.
- **Domain:** Entities, enums, and domain rules.
- **Infrastructure:** Database repositories and Kafka messaging.
- **Config:** Application and integration configuration.
- **Security:** JWT authentication and authorization.
- **Common:** Shared exceptions and utility classes.

## Database

M4 owns a dedicated MySQL database:

`enrollment_db`

The database contains the enrollment and assessment data managed by this service.

Database schema changes are managed through Flyway migrations.

The service must not directly access databases belonging to other LMS microservices.

## REST API

The service provides the following API endpoints:

### Enrollment

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/v1/courses/{courseId}/enrollments` | Enroll (learner). 202 with status `PENDING` until the catalog approves |
| GET | `/api/v1/enrollments?status&page&size` | My enrollments, paged |
| GET | `/api/v1/enrollments/{enrollmentId}` | One of my enrollments |
| GET | `/api/v1/courses/{courseId}/enrollments` | A course's learners (its trainer or an admin) |

### Assessment

Paths and bodies match P2, so the frontend works unchanged.

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/v1/courses/{courseId}/assessments` | Create, or replace when `assessmentId` is sent |
| GET | `/api/v1/courses/{courseId}/assessments` | List, with the caller's best score and attempts left |
| GET | `/api/v1/assessments/{assessmentId}` | One assessment; answers only for the trainer or an admin |
| PATCH | `/api/v1/assessments/{assessmentId}/attempt-limit` | Attempts per learner; `null` is unlimited |
| PATCH | `/api/v1/assessments/{assessmentId}/status` | Publish or archive |
| POST | `/api/v1/assessments/{assessmentId}/questions/ai-draft` | Draft questions from a lesson with Spring AI (FR-014) |

### Assessment Attempts

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/v1/assessments/{assessmentId}/attempts` | Submit answers; graded immediately |
| GET | `/api/v1/assessments/{assessmentId}/attempts?learnerId` | Own attempts; everyone's for the trainer or an admin |
| GET | `/api/v1/attempts/{attemptId}` | One attempt, question by question |

### Saga timeout

An enrollment still `PENDING` after 30 seconds (`saga.timeout-seconds`) is set to `REJECTED`, sent out as
`EnrollmentCancelled` and audited with `reason=TIMEOUT`. A catalog reply that arrives later is ignored.

### AI quiz drafting

The trainer sends `{"lessonId": 7, "count": 5}` for a **draft** assessment. The service reads the lesson's text from
content-service (`GET /api/v1/lessons/{id}/text`, with the trainer's own token), asks the chat model for multiple
choice questions, keeps only well formed ones and adds them with `source: AI_DRAFT`. The trainer reviews them and
publishes the assessment. Lesson text is cut at 8,000 characters and only its length and hash are logged.
If content-service or the model fails, the answer is 503 with `code: AI_UNAVAILABLE`. Both calls go through circuit
breakers (`contentService` and `llm`).

`AI_CHAT_MODEL=stub` (the default) answers with fixed sample questions, so dev, tests and CI need no key.
For a real model set `AI_CHAT_MODEL=openai`, `OPENAI_API_KEY`, and optionally `OPENAI_BASE_URL` (any OpenAI compatible
server) and `AI_MODEL` (default `gpt-4o-mini`).

### Completing a course

An enrollment is completed when content-service reports every required lesson done **and** every
published assessment has a passing attempt.

### Local copies

`course_ref` (title, trainer) and `user_ref` (name, email) are filled from `course.events` and
`identity.user.events`; lesson progress comes from `progress.events`.

## Kafka Integration

M4 participates in the LMS enrollment Saga using Apache Kafka.

The service integrates with the following messaging contracts:

### Command

- `ValidateCourse` — requests course validation before enrollment confirmation.

### Events

- `EnrollmentConfirmed`
- `EnrollmentCompleted`
- `EnrollmentCancelled`
- `AssessmentGraded` on `assessment.events`

Events follow the shared LMS event envelope and contract definitions.

Consumers must handle duplicate message delivery idempotently.

## Configuration

The service uses environment variables for deployment configuration.

| Variable | Default | Description |
|---|---|---|
| `SERVER_PORT` | `8084` | Application port |
| `DB_URL` | `jdbc:mysql://localhost:3306/enrollment_db?createDatabaseIfNotExist=true` | MySQL connection URL |
| `DB_USERNAME` | `root` | Database username |
| `DB_PASSWORD` | `root` | Database password |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka broker address |
| `EUREKA_CLIENT_SERVICE_URL_DEFAULTZONE` | `http://localhost:8761/eureka/` | Eureka server address |
| `CONTENT_URL` | `http://localhost:8083` | content-service, for AI drafting |
| `AI_CHAT_MODEL` | `stub` | `stub` or `openai` |
| `OPENAI_API_KEY`, `OPENAI_BASE_URL`, `AI_MODEL` | none, `https://api.openai.com`, `gpt-4o-mini` | Real model settings |

## Running Locally

### Prerequisites

- Java 21
- Maven
- MySQL 8.4
- Apache Kafka
- Eureka Discovery Server

### Build

From the service directory:

```bash
mvn clean package -DskipTests
```

### Run

```bash
mvn spring-boot:run
```

The service runs at:

`http://localhost:8084`

### Docker Build

From the service directory:

```bash
docker build -t enrollment-assessment-service .
```

### Docker Run

```bash
docker run -p 8084:8084 enrollment-assessment-service
```

Database, Kafka, and Eureka connection settings must be supplied through environment variables when running outside the shared Docker Compose environment.

## Tests

```bash
mvn verify
```

Docker must be running: the tests start a real MySQL 8.4 (Testcontainers). To use your own MySQL instead, set
`TEST_DB_URL`, `TEST_DB_USERNAME` and `TEST_DB_PASSWORD`. That schema gets emptied. Kafka isn't needed: tests hand
messages to the listeners and read outgoing ones from the outbox.

The enrollment and assessment rules are ported from P2's `EnrollmentApiTest` and `AssessmentApiTest`.
`mvn verify` fails below 95% line or branch coverage.

## Health and Monitoring

Spring Boot Actuator exposes:

- `/actuator/health`
- `/actuator/info`
- `/actuator/prometheus`
- `/swagger-ui.html` and `/v3/api-docs`

Saga outcomes are written to the `AUDIT` log (`ENROLLMENT_CONFIRMED`, `ENROLLMENT_REJECTED`).

These endpoints support service health monitoring and Prometheus metrics collection.

## Service Port

| Service | Port |
|---|---:|
| Enrollment & Assessment (M4) | 8084 |

## Development Status

M4 is developed as an independent LMS microservice. Its implementation includes enrollment management, assessment management, attempt processing, database persistence, and Kafka Saga integration.
