# Runbook: course-catalog-service and review-service

| | course-catalog-service | review-service |
|---|---|---|
| Port | 8082 | 8085 |
| Health | `/actuator/health` | `/actuator/health` |
| Metrics | `/actuator/prometheus` | `/actuator/prometheus` |
| Schema | `catalog_db` | `review_db` |

## Start and stop

With the team stack, from `infrastructure/docker` (needs `.env`, see `.env.example`):

```bash
docker compose up -d --build
docker compose stop course-catalog-service review-service
```

On your own machine: see `services/README.md`.

## Logs

```bash
docker logs -f course-catalog-service
docker logs -f review-service | grep AUDIT     # publish, archive, moderation
```

Every line carries a `traceId`. Search for it in Grafana (Loki) to see the same request in every service, and in
Tempo for the trace.

## Is it healthy?

- `/actuator/health` says `UP` and the service shows as `UP` in Eureka (`http://localhost:8761`).
- Events waiting to go out: `select count(*) from outbox_event where sent_at is null;` should be near 0.
  A growing number means Kafka is unreachable. The events stay safe and go out when Kafka is back.
- Messages that kept failing are on the `.DLT` topics, for example `enrollment.events.DLT`.

## Roll back

Images are tagged with the commit. Start the previous tag:

```bash
docker compose ... up -d course-catalog-service   # after setting the image tag back
```

Flyway only adds; it never edits an applied migration. If a new migration must be undone, write a new one that
reverses it.

## Kill one replica

Both services keep no state in memory. Stop one copy and the gateway sends traffic to the other once Eureka
notices (about 30 seconds). The outbox lock makes sure only one copy sends events at a time.

## Common problems

| Symptom | Cause | Fix |
|---|---|---|
| 401 on every call | `LMS_JWT_SECRET` differs from identity's | use the same secret everywhere |
| Gateway answers 503 for a while after start | Eureka hasn't listed the service yet | wait 30 to 60 seconds |
| Review says "Finish the course" for a finished learner | `EnrollmentCompleted` not received | check M4 sends it on `enrollment.events` |
| AI draft answers 503 `AI_UNAVAILABLE` | AI is off or the model is down | set `AI_PROVIDER=openai` and `AI_BASE_URL` |
