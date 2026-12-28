# Identity service (M1)

Accounts, roles and login tokens for the LMS. Port 8081, database `identity_db`.

## Endpoints

Through the gateway the paths are the same (`http://localhost:8080/api/v1/...`).

| Method | Path | Who | Does |
|---|---|---|---|
| POST | `/api/v1/auth/register` | anyone | Sign up. No role means LEARNER. Only an admin can create TRAINER or ADMIN accounts |
| POST | `/api/v1/auth/login` | anyone | Access token (15 min) and refresh token (7 days). 401 bad password, 403 inactive, 423 locked |
| POST | `/api/v1/auth/refresh` | anyone with a refresh token | New access and refresh tokens. The old refresh token stops working |
| GET | `/api/v1/users/me` | logged in | Own profile |
| PUT | `/api/v1/users/me` | logged in | Change name or email |
| PATCH | `/api/v1/users/me/password` | logged in | Change password |
| GET | `/api/v1/admin/users` | ADMIN | List users, filter by `role` and `isActive` |
| PATCH | `/api/v1/admin/users/{id}/roles` | ADMIN | Add a role |
| PATCH | `/api/v1/admin/users/{id}/status` | ADMIN | Activate or deactivate. Inactive users can't log in |

Five wrong passwords in a row lock the account for 15 minutes.
Swagger UI: `http://localhost:8081/swagger-ui.html`.

## Tokens

HS256, signed with `JWT_SECRET`, which every service shares. Claims: `sub` (user UUID), `iss` (`p2-lms`), `aud` (`p4-rag-api`), `email`, `name`, `roles`.
Refresh tokens are random strings. Only their SHA-256 hash is stored.

## Events

Topic `identity.user.events`: `UserRegistered`, `UserStatusChanged`, `UserRolesChanged`, in the shared envelope (`contracts/events`).
Role and status changes are also written to the `AUDIT` log.

## Settings

| Variable | Default |
|---|---|
| `JWT_SECRET` | none, required (32+ characters) |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | `jdbc:mysql://localhost:3306/identity_db`, `identity_user`, `identity_pass` |
| `KAFKA_BOOTSTRAP` | `localhost:9092` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | empty. When set, this admin is created at startup if there is none |
| `OTLP_TRACES_ENDPOINT` | `http://localhost:4318/v1/traces` |

## Run and test

```bash
mvn spring-boot:run
mvn verify   # tests, then a 95% line and branch coverage gate
```

The repository and full-stack tests use Testcontainers and are skipped when Docker isn't running.
To run everything together use `infrastructure/docker` (see the README there).
