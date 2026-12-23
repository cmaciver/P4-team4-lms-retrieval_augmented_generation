# Running the LMS with Docker

From the repo root. Copy `.env.example` to `.env` in this folder and fill it in first.

| Command | Files | What you get |
|---|---|---|
| `make up` | `docker-compose.yml` | dev: every service, MySQL, Kafka, the frontend on http://localhost:3000, the gateway on 8080 |
| `make up ENV=stage` | + `docker-compose.stage.yml` | stage profile from `config-repo/stage`, the JWT secret and MySQL root password as Docker secrets, restart policies, memory limits, HTTPS on https://localhost (self signed) |
| `make up ENV=prod-like` | + `docker-compose.prod.yml` | stage plus 2 replicas of the gateway, identity, catalog and enrollment, `config-repo/prod` (actuator limited to health and prometheus) |
| `make up-all` (any ENV) | + `docker-compose.observability.yml`, `docker-compose.elk.yml` | Prometheus, Grafana, Loki, Tempo, plus Elasticsearch and Kibana on http://localhost:5601 (needs about 2 GB more memory) |
| `make down` | | stops it |

`make up ENV=stage` and `ENV=prod-like` first run `make secrets` (writes `secrets/jwt_secret` and
`secrets/mysql_root_password` from `.env`) and `make certs` (a self signed certificate in `tls/certs`). Both folders
are gitignored. Inside the containers the secrets are files under `/run/secrets`, not environment variables:
services read them through `optional:configtree:/run/secrets/`.

In prod-like the gateway has no host port. Everything goes through the TLS proxy (`tls/nginx.conf`) on 443, which
also sets HSTS, CSP and the other security headers. Port 80 redirects to https.

Kibana: create a data view for `lms-logs-*`. Filebeat reads every container's output, the same logs Loki gets.
