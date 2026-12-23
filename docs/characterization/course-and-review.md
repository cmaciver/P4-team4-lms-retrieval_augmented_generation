# P2 characterization: course (M2) and review (M5)

Backlog item P3-PLT-003. The P2 monolith in `OLD_backend/lms` already has API-level tests for these two modules
(`CourseApiTest`, `ReviewApiTest`). They are the characterization suite: what P2 does, written down as tests.

## Baseline (recorded 17 Dec 2026, P2 at commit a4d2827)

`cd OLD_backend/lms && ./mvnw verify` (Java 25, H2 in memory)

| | Tests | Result | Line coverage | Branch coverage |
|---|---|---|---|---|
| Whole P2 backend | 119 | all green | 99.6% | 90.9% |
| Course module (`CourseController`, `CourseService`) | 14 in `CourseApiTest` | all green | 99.2% | 92.9% |
| Review module (`ReviewController`, `ReviewService`) | 10 in `ReviewApiTest` | all green | 100% | 95.7% |

## The same cases against the new services

The P2 cases are ported to the new services, so the extracted code is checked against the same behaviour:

- `services/course-catalog-service/src/test/java/.../api/P2CourseParityTest.java` (16 tests)
- `services/review-service/src/test/java/.../api/P2ReviewParityTest.java` (11 tests)

Both run in each service's normal `./mvnw verify` and in CI.

Fixed while porting, so the new services now behave like P2:

- logged-out visitors can browse the catalogue, open a published course, and read reviews and ratings
- an admin can delete any review
- reviews can be sorted by `rating` or `createdAt`, ascending or descending
- the average rating has one decimal (4.3, not 4.33)
- courses can be sorted by `createdAt`; a blank sort means title
- "my courses" and the admin course list default to 50 per page
- a cancelled enrollment no longer counts as enrolled (`EnrollmentCancelled` event from M4)
- reviews or rating for a course that doesn't exist answer 404
- a bad number in the query (`page=abc`) answers 400 `MALFORMED_REQUEST`

## Differences on purpose

| P2 | New services | Why |
|---|---|---|
| Publishing needs at least one lesson | not checked | lessons belong to M3; needs an event from content-service |
| Modules, lesson count, minutes, progress filled in | empty or 0 | M3 owns them; the frontend gets them from M3 |
| Notifications on publish and moderation | not sent here | M6 builds them from our Kafka events |
| Reviewing an enrollment that doesn't exist: 404 | 403 | review-service only knows finished enrollments, so it can't tell "unknown" from "not finished" |
| Error `code` values like `NOT_FOUND`, `CONFLICT` | more specific codes | the frontend reads only the status, `message` and `fieldErrors` |
| Hard delete of reviews | soft delete | same result for callers; keeps history for the rating events |
