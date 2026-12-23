# Architecture decisions: where the team departed from the design document

Siva's HLD/LLD describes one stack. The team agreed on five changes. Each record says what we
decided, why, and what it costs.

## T-1. HS256 tokens with a shared secret

**Decision.** identity-service signs access tokens with HS256. The gateway and every service check them
with the same secret, `JWT_SECRET`. In stage and prod-like the secret is a Docker secret file, not an
environment variable. The design asked for RS256 with a JWKS endpoint.

**Why.** One secret is simple to set up for a two-sprint project. There is no key endpoint to serve,
cache or rotate.

**Cost.** Any service that can check a token can also make one. A leaked secret lets someone forge
tokens for every service. Changing the secret means restarting every service together.

## T-2. MySQL instead of PostgreSQL

**Decision.** One MySQL server holds a separate database for each service. Each service has its own
database user, and that user can only reach its own database. The design asked for one PostgreSQL
container per service.

**Why.** The team knows MySQL, and one server uses far less memory on a laptop than six.

**Cost.** If the MySQL container stops, every service loses its database at once. The rule that no
service reads another's data rests on database users, not on separate containers.

## T-3. Eureka for service discovery

**Decision.** Services register with Eureka (`discovery-server`). The gateway finds them there and
spreads requests across replicas. The design said to use Docker Compose DNS names and no Eureka.

**Why.** Prod-like runs two replicas of the gateway, identity, catalog and enrollment. Eureka lets the
gateway see each replica and move off one that stops.

**Cost.** One more container to run. Eureka is slow to notice a dead replica by default, so prod-like
shortens the lease to 10 seconds and the gateway checks instances every 2 seconds.

## T-4. Tempo instead of Jaeger for traces

**Decision.** Services send traces over OTLP to Grafana Tempo. Traces are read in Grafana. The design
named Jaeger.

**Why.** Metrics, logs and traces sit in one tool, Grafana. A trace links straight to its log lines in
Loki.

**Cost.** There is no Jaeger screen. Anyone used to Jaeger looks for traces in Grafana instead.

## T-5. Alloy instead of Promtail for logs

**Decision.** Grafana Alloy reads every container's logs and sends them to Loki. The design named
Promtail.

**Why.** Grafana Labs has deprecated Promtail in favour of Alloy.

**Cost.** Alloy finds containers through the Docker socket. That socket gives wide control over
Docker, even when mounted read-only, so Alloy runs only in the observability stack.
