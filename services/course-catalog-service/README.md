# Course catalog service (M2)

Courses, categories, search and the course lifecycle. Answers the saga's course check and drafts course descriptions with Spring AI.

Running, testing, events, settings and rules: [../README.md](../README.md).

Code under `com.project3.lms.catalog`:

| Package | Holds |
|---|---|
| `api` | REST controllers and request/response records |
| `application` | use cases and transactions |
| `domain` | entities and rules |
| `infrastructure` | database repositories; `infrastructure/messaging` has Kafka listeners and the outbox |
| `infrastructure/ai` | Spring AI client behind a circuit breaker |
| `security` | token checking |
| `config` | Kafka topics, error handling, sample data, AI breaker |
| `common` | error body, paging, trace ids |

Database changes are Flyway files in `src/main/resources/db/migration`. Sample data is in `src/main/resources/db/seed`.
The API contract is `contracts/openapi/catalog/openapi.json` at the repo root.
