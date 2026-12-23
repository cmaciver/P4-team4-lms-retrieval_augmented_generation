# Review service (M5)

Course reviews, ratings and moderation. Only learners who finished a course can review it.

Running, testing, events, settings and rules: [../README.md](../README.md).

Code under `com.project3.lms.review`:

| Package | Holds |
|---|---|
| `api` | REST controllers and request/response records |
| `application` | use cases and transactions |
| `domain` | entities and rules |
| `infrastructure` | database repositories; `infrastructure/messaging` has Kafka listeners and the outbox |
| `security` | token checking |
| `config` | Kafka topics, error handling, sample data |
| `common` | error body, paging, trace ids |

Database changes are Flyway files in `src/main/resources/db/migration`. Sample data is in `src/main/resources/db/seed`.
The API contract is `contracts/openapi/review/openapi.json` at the repo root.
