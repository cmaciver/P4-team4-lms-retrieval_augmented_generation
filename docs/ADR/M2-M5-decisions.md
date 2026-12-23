# Architecture decisions: course catalog (M2) and reviews (M5)

Short records of the choices behind `course-catalog-service` and `review-service`. Each one says what we
decided, why, and what it costs.

## M2-1. Keep local copies of other services' facts

**Decision.** The catalog keeps its own copy of enrollments (from M4's events) and course ratings (from our review
events) in `course_enrollment` and `course_rating`.

**Why.** A course list shows enrollment counts and ratings. Asking M4 and M5 over REST for every row would make the
catalogue slow and would break when either service is down.

**Cost.** Copies can lag a second behind. Every update is safe to apply twice, so repeated events do no harm.

## M2-2. Answer the enrollment saga through Kafka

**Decision.** M4 sends `ValidateCourse` on `enrollment.commands`. The catalog replies `CourseValidated` or
`CourseRejected` (`COURSE_NOT_FOUND`, `COURSE_NOT_PUBLISHED`) on `enrollment.events`, the topics Jakob set.

**Why.** The saga stays asynchronous, and a repeated command gets the same reply because the reply id comes from
the command id.

## M2-3. Spring AI drafts course descriptions

**Decision.** `POST /courses/{id}/description/ai-draft` returns a draft the trainer edits and saves. Nothing is
saved by the AI. It is off unless `AI_PROVIDER=openai` is set, and works with a local Ollama model.

**Why.** Siva's guidelines give Spring AI to M2. Quiz drafting lives in M4's service, so the catalog drafts the
thing it owns: course descriptions.

**Cost.** Calls go through a circuit breaker, a timeout and a limit of 5 at once, so a slow model can't take the
service down. Tests use a stand-in model.

## M5-1. Reviews are allowed from a local eligibility list

**Decision.** `eligibility_projection` holds the enrollments M4 reports as completed. A learner may review only an
enrollment in that list that belongs to them.

**Why.** No call to M4 when a review is written, and the rule still holds if M4 is down.

**Cost.** Review-service can't tell "unknown enrollment" from "not finished yet", so both answer 403.

## M5-2. Reviews wait for approval

**Decision.** New and edited reviews are `PENDING` until an admin approves or rejects them. Only approved reviews
count towards the rating. A rejected review is locked.

**Why.** This is how P2 and the frontend work. Siva's design describes hide and show instead; rejecting does the
same job.

## Shared by both services

- **Database:** one MySQL server with its own schema and login per service (`catalog_db`, `review_db`), as in the
  team compose file. Flyway owns each schema.
- **Events:** written to an outbox table in the same transaction as the change, then sent by a relay. One copy of
  the service sends at a time, so events stay in order even with two replicas.
- **Tokens:** signed with the shared secret like the P2 login code. `identity-service` tokens work as they are.
- **Ids:** user ids are UUIDs from `identity-service`, as the team agreed and as Siva's data model says. Course,
  review and enrollment ids stay numbers, as in P2 and the frontend. Old numeric user ids were turned into
  `00000000-0000-0000-0000-<hex>` by the V5 (catalog) and V4 (review) migrations.
