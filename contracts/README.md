# Contracts

Shared API and event definitions. Services share these files, not code.

| Folder | Holds | Owner |
|---|---|---|
| `openapi/catalog` | course-catalog-service API | M2 |
| `openapi/review` | review-service API | M5 |
| `openapi/content` | content-service API | M3 |
| `events/envelope.schema.json` | the envelope every Kafka message uses | all |
| `events/course` | events course-catalog-service sends | M2 |
| `events/review` | events review-service sends | M5 |
| `events/progress` | events content-service sends | M3 |
| `events/assessment` | quiz results enrollment-assessment-service sends | M4 |
| `events/enrollment` | what M2, M3 and M5 expect from M4 | M4 with M2 and M3 |

Event schemas are named `<EventType>.v<schemaVersion>.schema.json`. A breaking change gets a new version file and
a higher `schemaVersion` in the envelope. Each service's tests check the events it sends against these schemas,
and `contract-validation.yml` blocks breaking API changes in pull requests.
