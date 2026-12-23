# Notification Reporting Service (M6)

The Notification Reporting Service handles LMS notifications and administrative reporting. It was migrated from Module 6 of the original LMS monolith into an independent Spring Boot microservice.

**Current status:** Running with the full team stack. Events arrive over Kafka and the API is reached through the gateway.

## 1. What the Service Does

- Consumes LMS events from Kafka.
- Creates notifications for learners, trainers, and administrators.
- Maintains local projections of users, courses, enrollments, reviews, and assessment attempts.
- Provides REST endpoints for retrieving and managing notifications.
- Provides administrative reporting using locally maintained data.
- Uses JWT authentication to identify users.
- Tracks processed event IDs to avoid duplicate processing.

Other microservices should publish events to Kafka. They should **not directly call the notification service's internal methods or access its database**.

## 2. REST API

Base path: `/api/v1`

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/notifications` | Get the authenticated user's notifications |
| GET | `/notifications/unread-count` | Get unread notification count |
| PATCH | `/notifications/{id}/read` | Mark notification as read |
| PATCH | `/notifications/{id}/unread` | Mark notification as unread |
| PATCH | `/notifications/{id}/archive` | Archive notification |
| PATCH | `/notifications/read-all` | Mark all notifications as read |
| GET | `/admin/reports/summary` | Get administrative report (ADMIN only) |

Notifications use these statuses: `UNREAD`, `READ`, `ARCHIVED`.

## 3. Required Changes for Other Microservices

Each service must publish Kafka events when relevant domain actions successfully occur.

**Important:** Event names and payload field names must match the contracts below. The notification processor ignores unknown event types.

### Identity Service

Topic: `identity.user.events`

| Event | Required fields |
|---|---|
| `UserRegistered` | `userId` |
| `UserStatusChanged` | `userId`, `status` |
| `UserRolesChanged` | `userId`, `roles` |

Additional fields for registration: `fullName`, `status`, `roles`.

**Required changes:**
- Publish an event when a user registers.
- Publish an event when account status changes.
- Publish `UserRolesChanged` whenever user roles change.
- Ensure `userId` matches the JWT `sub` value.
- Tokens are HS256, signed with the shared `JWT_SECRET`, issuer `p2-lms`, with a `roles` claim.

`UserRolesChanged` is important because the notification service uses its local user projection for administrator notifications and reporting.

### Course Service

Topic: `course.events`

| Event | Required fields |
|---|---|
| `CoursePublished` | `courseId` |
| `CourseArchived` | `courseId` |

Include `title` and `trainerId` whenever available.

**Required changes:**
- Publish `CoursePublished` after a course is successfully published.
- Publish `CourseArchived` after a course is archived.

Effects: Course publication notifies administrators. Course archival notifies learners with confirmed enrollments.

### Enrollment Service

Topic: `enrollment.events`

| Event | Required fields |
|---|---|
| `EnrollmentConfirmed` | `enrollmentId`, `learnerId`, `courseId` |
| `EnrollmentCancelled` | `enrollmentId`, `learnerId`, `courseId` |
| `EnrollmentCompleted` | `enrollmentId`, `learnerId`, `courseId` |

Additional fields: `courseTitle`, `trainerId`, and `reason` when applicable.

**Required changes:**
- Publish `EnrollmentConfirmed` after successful enrollment.
- Publish `EnrollmentCancelled` when enrollment is rejected or cancelled.
- Publish `EnrollmentCompleted` when a learner completes a course.

**Naming matters:** Topic, event types and the payload id all use `enrollment` (`enrollmentId`).

Effects:
- Confirmation → learner receives `ENROLLED`; trainer receives `NEW_ENROLLMENT`.
- Cancellation → learner receives `ENROLLMENT_REJECTED`.
- Completion → learner receives `COURSE_COMPLETED`.

### Content / Learning Service

Topic: `progress.events`

| Event | Required fields |
|---|---|
| `LessonCompleted` | `learnerId`, `courseId` |

**Required additional field:** `completionPercent` (numeric, 0–100).

**Required changes:**
- Publish `LessonCompleted` when a learner completes a lesson.
- Include the learner ID, course ID, and updated completion percentage.

The completion percentage is needed to update progress reporting. Without it, the current processor skips the progress update.

### Assessment Service

Topic: `assessment.events`

| Event | Required fields |
|---|---|
| `AssessmentGraded` | `attemptId`, `learnerId`, `passed` |

Additional fields: `courseId`, `score`, `assessmentTitle`.

**Required changes:**
- Publish `AssessmentGraded` after an assessment is graded.
- Include a boolean `passed` value.
- Include the attempt ID and learner ID.

Effects: Learners receive `ASSESSMENT_PASSED` or `ASSESSMENT_FAILED`.

### Review Service

Topic: `review.events`

| Event | Required fields |
|---|---|
| `ReviewCreated` | `reviewId`, `courseId` |
| `ReviewModerated` | `reviewId`, `status` |
| `ReviewUpdated` | `reviewId` |
| `ReviewDeleted` | `reviewId` |

Additional fields: `learnerId` and `rating` for reporting and learner notifications.

**Required changes:**
- Publish `ReviewCreated` when a review is submitted.
- Publish `ReviewModerated` when moderation status changes.
- Publish `ReviewUpdated` when a review changes.
- Publish `ReviewDeleted` when a review is removed.
- Include learner ID and rating wherever available.

**Important field difference:**
- `ReviewCreated` uses `moderationStatus`.
- `ReviewModerated` uses `status`.

Supported moderation values include `APPROVED`, `REJECTED`, `VISIBLE`, `HIDDEN`, and `PENDING`.

Effects:
- New pending reviews notify administrators.
- Approved reviews notify the learner.
- Rejected/hidden reviews notify the learner.

## 4. Kafka Event Format

All services should use the agreed shared event envelope:

```json
{
  "eventId": "unique-event-id",
  "eventType": "CoursePublished",
  "schemaVersion": 1,
  "occurredAt": "2026-12-18T15:30:00Z",
  "traceId": "trace-123",
  "payload": {
    "courseId": "course-123",
    "title": "Introduction to Java",
    "trainerId": "trainer-123"
  }
}
```

Every event must:
- Have a unique `eventId`.
- Use the exact event type listed above.
- Include all required payload fields.
- Be published after the corresponding operation succeeds.

The serialized envelope must match the actual `EventEnvelope` and listener configuration. Confirm field names with the notification team before integrating.

## 5. Running the Service

Requirements:
- Java 21
- Maven
- MySQL 8
- Kafka (unless disabled for standalone testing)
- The shared `JWT_SECRET` that identity-service signs tokens with

From the service directory:

```bash
mvn clean verify
mvn spring-boot:run
```

Configuration is provided through environment variables:

| Variable | Purpose |
|---|---|
| `DB_URL` | MySQL connection URL |
| `DB_USERNAME` | Database username |
| `DB_PASSWORD` | Database password |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka broker |
| `KAFKA_LISTENERS_ENABLED` | Enable/disable Kafka listeners |
| `LMS_JWT_SECRET` | Shared HS256 secret (same as identity-service) |

The service runs on port `8086`.

For standalone testing without Kafka:

```text
KAFKA_LISTENERS_ENABLED=false
```

Database: `notification_db`. Flyway manages its schema.

## 6. Testing Status

Latest automated test results:

```text
Tests run: 82
Failures: 0
Errors: 0
Skipped: 0

BUILD SUCCESS
```

Tests cover:
- REST notification endpoints.
- Event envelope handling.
- Kafka listener behavior.
- Event processing and projection updates.
- Notification creation and management.
- Administrative reporting.
- JWT current-user identification.
- Exception handling.

The full flow (enrol, complete, review, archive) has also been run end to end through the gateway with real Kafka and MySQL.

## 7. Integration Tasks

- [x] Agree on Kafka topics and event contracts across teams.
- [x] Implement the required event producers in each service.
- [x] Confirm event envelope serialization and payload field names.
- [x] Configure the shared Kafka broker.
- [x] Configure JWT integration with Identity (shared HS256 secret).
- [x] Add the notification service to shared Docker Compose.
- [x] Configure the API gateway route.
- [x] Connect the frontend to the notification endpoints.
- [x] Test real events end to end.
