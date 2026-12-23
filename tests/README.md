# System tests

These run against the whole stack through the gateway. Start it first with `make up` (or the compose command in
`infrastructure/docker`). Unit and integration tests live in each service and run with `mvn verify`.

| Folder | Tool | What it checks | Run |
|---|---|---|---|
| `api/` | curl | Every service answers through the gateway, API docs, 401 and 403 rules, the main flow | `make test-api` |
| `e2e/journeys` | Playwright (API) | Six journeys through the gateway: browse, sign up, build a course, enrol and finish, review and approve, notifications and dashboard | `make test-e2e` |
| `e2e/ui` | Playwright (Chrome) | The same story clicked through the real frontend: sign up, find and enrol, complete the lesson, review, admin approval, inbox, trainer view | `make test-ui` |
| `perf/load.js` | k6 | 100 users browsing for 2 minutes. p95 under 500 ms, under 1% errors (NFR-003, NFR-004) | `make load` |
| `perf/stress.js` | k6 | Twice the target rate. Requests are answered or turned away with 429 or 503 within 1 s (NFR-005) | `make stress` |

All of them read `GATEWAY` (default `http://localhost:8080`). The UI tests also read `FRONTEND` (default `http://localhost:3000`)
and use the installed Google Chrome (`PW_CHANNEL=chromium` uses Playwright's own browser instead). The API and journey tests also need the first admin:
`ADMIN_EMAIL` and `ADMIN_PASSWORD`, the same values as in `infrastructure/docker/.env`.

The gateway allows 20 logins a minute per address. The journeys log in a handful of times, so they stay under it.
The load test first registers and logs in one learner per virtual user, slowed to the 20 per minute login limit, so setup takes about 10 minutes. Each user then stays under the 100 requests per minute limit.
k6 has to be installed separately (https://k6.io).
