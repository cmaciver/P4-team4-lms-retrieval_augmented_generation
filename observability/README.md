# LMS Microservices Observability Stack (M3 + M6)

## Overview

The LMS Observability Stack provides centralized monitoring for all Project 3 microservices using:

- **Prometheus** – Metrics collection and monitoring.
- **Grafana** – Dashboards and visualization.
- **Loki** – Log storage and querying.
- **Tempo** – Distributed trace storage.
- **Grafana Alloy** – Docker container log collection.

Each LMS microservice exposes its own metrics and exports distributed traces. The shared observability infrastructure collects, stores, and visualizes this information.

### Docker Compose Structure

The setup uses two Docker Compose files that should **always be started and stopped together**:

| File | Responsibility |
|---|---|
| `infrastructure/docker/docker-compose.yml` | LMS application services |
| `infrastructure/docker/docker-compose.observability.yml` | Monitoring infrastructure and per-service tracing endpoint overrides |

Both files share the same Docker network, allowing containers to communicate using service names.

---

## Quick Reference

| Tool | URL | Purpose |
|---|---|---|
| Grafana | http://localhost:3001 | Dashboards and visualization |
| Prometheus | http://localhost:9090 | Metrics and monitoring |
| Prometheus Targets | http://localhost:9090/targets | Check service scrape health |
| Loki | http://localhost:3100/ready | Log storage health |
| Tempo | http://localhost:3200/ready | Trace storage health |
| Alloy | http://localhost:12345 | Log collection pipeline |

**Grafana credentials:**

- Username: `admin`
- Password: `admin` by default, or the password configured in `.env`.

**Grafana data source URLs (inside Docker):**

```text
http://prometheus:9090
http://loki:3100
http://tempo:3200
```

---

## Architecture

```text
                LMS MICROSERVICES
 ┌──────────────────────────────────────────────┐
 │ API Gateway                                  │
 │ Identity · Course · Content                  │
 │ Enrollment · Review · Notification          │
 └──────────────────────────────────────────────┘
                       |
              Metrics · Logs · Traces
                       |
                       v
             OBSERVABILITY STACK
 ┌──────────────────────────────────────────────┐
 │ Prometheus       Metrics collection          │
 │ Alloy            Docker log collection       │
 │ Loki             Log storage                 │
 │ Tempo            Distributed trace storage  │
 │ Grafana          Visualization               │
 └──────────────────────────────────────────────┘
```

Each service is responsible for exposing its own metrics and exporting traces. The shared infrastructure handles collection, storage, and visualization.

## Repository Structure

```text
P3-team4-lms-microservices/
│
├── infrastructure/
│   └── docker/
│       ├── docker-compose.yml
│       ├── docker-compose.observability.yml
│       └── .env
│
├── observability/
│   ├── prometheus/
│   │   ├── prometheus.yml
│   │   └── alerts.yml
│   │
│   ├── loki/
│   │   └── loki-config.yml
│   │
│   ├── tempo/
│   │   └── tempo.yml
│   │
│   ├── alloy/
│   │   └── config.alloy
│   │
│   └── grafana/
│       └── provisioning/
│
├── platform/
│   └── api-gateway/
│
└── services/
    ├── identity-service/
    ├── course-catalog-service/
    ├── content-service/
    ├── enrollment-assessment-service/
    ├── review-service/
    └── notification-reporting-service/
```

---

# Part 1 — Shared Infrastructure Setup

This section is completed once by the shared infrastructure owner (M3/M6).

## 1.1 Verify Docker Networking

Both Compose files must use the same Docker network.

The observability override should match the network already declared in the base `docker-compose.yml`.

For example:

```yaml
networks:
  lms-network:
    driver: bridge
```

All application and observability containers must be connected to this network.

This allows containers to communicate using Docker service names, such as:

- `api-gateway`
- `content-service`
- `prometheus`
- `tempo`
- `loki`

## 1.2 Configure Grafana Credentials

Create or edit:

`infrastructure/docker/.env`

```env
GRAFANA_ADMIN_USER=admin
GRAFANA_ADMIN_PASSWORD=change-me
```

The `.env` file must:

- Be located alongside the Docker Compose files.
- Be included in `.gitignore`.
- Never contain credentials committed to Git.

The observability Compose file should map these variables to Grafana:

```yaml
environment:
  GF_SECURITY_ADMIN_USER: ${GRAFANA_ADMIN_USER:-admin}
  GF_SECURITY_ADMIN_PASSWORD: ${GRAFANA_ADMIN_PASSWORD:-admin}
  GF_USERS_ALLOW_SIGN_UP: "false"
```

## 1.3 Verify Prometheus Configuration

File:

`observability/prometheus/prometheus.yml`

Prometheus must be configured to scrape:

1. Its own metrics.
2. Loki.
3. Tempo.
4. Each enabled LMS microservice.

The metrics endpoint for Spring Boot services is:

```text
/actuator/prometheus
```

The API gateway is already configured as a target:

```yaml
- job_name: lms-services
  metrics_path: /actuator/prometheus
  static_configs:
    - targets: ["api-gateway:8080"]
      labels: { application: api-gateway }
```

Leave other services commented out until their owners have completed their configurations and confirmed their internal ports.

**Important:** The `application` label is assigned by Prometheus. Do not also configure `management.metrics.tags.application` in individual services.

## 1.4 Start Both Compose Files

Run the commands from:

```bash
cd infrastructure/docker
```

Start the complete environment:

```bash
docker compose -f docker-compose.yml -f docker-compose.observability.yml up -d --build
```

Check running containers:

```bash
docker compose -f docker-compose.yml -f docker-compose.observability.yml ps
```

All containers should be running without restarting.

## 1.5 Verify Grafana and Data Sources

Open Grafana:

http://localhost:3001

Log in using the credentials configured in `.env`.

Navigate to:

**Connections → Data Sources**

Verify that all three data sources are configured and pass their connection tests:

- Prometheus: `http://prometheus:9090`
- Loki: `http://loki:3100`
- Tempo: `http://tempo:3200`

---

# Part 2 — Per-Service Configuration

Every microservice owner follows these steps.

The general process is identical, but some services require additional configuration depending on whether they use Kafka, Spring Security, or reactive WebFlux.

## 2.1 Add Dependencies to pom.xml

Before adding dependencies, search the existing `pom.xml` to avoid duplicates.

All services need the following four dependencies.

**Metrics and Actuator:**

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>

<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-registry-prometheus</artifactId>
    <scope>runtime</scope>
</dependency>
```

**Distributed Tracing:**

```xml
<dependency>
    <groupId>io.micrometer</groupId>
    <artifactId>micrometer-tracing-bridge-otel</artifactId>
</dependency>

<dependency>
    <groupId>io.opentelemetry</groupId>
    <artifactId>opentelemetry-exporter-otlp</artifactId>
</dependency>
```

Do not manually specify versions if they are managed by the Spring Boot dependency management configuration.

## 2.2 Configure application.yml

Open:

`src/main/resources/application.yml`

Merge the following settings into the existing `management`, `logging`, and `spring` sections.

**Important:** Do not create duplicate top-level YAML keys.

```yaml
spring:
  application:
    name: <service-name>

management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus

  metrics:
    distribution:
      percentiles-histogram:
        http.server.requests: true

  tracing:
    sampling:
      probability: ${TRACING_SAMPLING_PROBABILITY:1.0}

  otlp:
    tracing:
      endpoint: ${OTLP_TRACING_ENDPOINT:http://localhost:4318/v1/traces}

logging:
  pattern:
    correlation: "[${spring.application.name:},traceId=%X{traceId:-},spanId=%X{spanId:-}] "
```

Replace `<service-name>` with the actual Spring application name.

For example:

```yaml
spring:
  application:
    name: notification-reporting-service
```

### What These Settings Do

| Setting | Purpose |
|---|---|
| Actuator exposure | Makes health, info, and Prometheus endpoints available |
| Percentile histogram | Collects HTTP response-time distribution metrics |
| Sampling probability | Determines how many requests generate traces |
| OTLP endpoint | Exports traces to Tempo |
| Correlation pattern | Adds trace and span IDs to log lines |

**Sampling note:** `1.0` means 100% sampling and is suitable for development. Production environments should generally use an appropriate lower sampling rate.

**Logback note:** If the service has a `logback-spring.xml`, configure the trace ID pattern in that file instead. Its custom configuration can override Spring Boot's logging pattern properties.

## 2.3 Configure Kafka Tracing (Kafka Services Only)

Services that publish or consume Kafka messages should enable Kafka observations.

Merge the following into the existing `spring.kafka` block:

```yaml
spring:
  kafka:
    template:
      observation-enabled: true
    listener:
      observation-enabled: true
```

This enables observation of Kafka producer and consumer operations and helps propagate tracing context across messaging operations.

Do not add these settings to services that do not use Kafka.

If a Kafka configuration already exists, merge the settings rather than creating another `spring.kafka` section.

## 2.4 Configure Spring Security

Services using Spring Security must allow Prometheus to access the Actuator metrics endpoint without authentication.

Add the following to the existing Security configuration:

```java
.requestMatchers(
    "/actuator/health",
    "/actuator/health/**",
    "/actuator/info",
    "/actuator/prometheus"
).permitAll()
```

Keep all existing authentication and authorization rules intact.

Prometheus does not automatically send the application's JWT, so these endpoints need to be accessible to the monitoring infrastructure.

**Security consideration:** Restrict management endpoints to the trusted monitoring network. For the API gateway, preferably configure a separate management port rather than exposing Actuator on the public application port.

## 2.5 Configure the Docker Tracing Endpoint

Services running inside Docker must send traces to Tempo using its Docker service name.

Add the following environment override to the service's existing definition in:

`infrastructure/docker/docker-compose.observability.yml`

Example:

```yaml
content-service:
  environment:
    OTLP_TRACING_ENDPOINT: http://tempo:4318/v1/traces
```

The service must already be defined in the base `docker-compose.yml`.

The API gateway already has this override configured.

For services running directly from the IDE, use:

```text
http://localhost:4318/v1/traces
```

No Docker environment override is necessary when using this local endpoint.

## 2.6 Configure Prometheus Scraping

Open:

`observability/prometheus/prometheus.yml`

Find the `lms-services` section and add or uncomment the service's target.

Example:

```yaml
- targets: ["content-service:8083"]
  labels: { application: content-service }
```

Use:

- The actual Docker Compose service name.
- The internal application port (`server.port`).
- The service's actual application name for the `application` label.

Do not use the host-mapped port when scraping a container over the Docker network.

For services running directly from the IDE, use:

```yaml
- targets: ["host.docker.internal:8083"]
  labels: { application: content-service }
```

Replace the port with the actual service port.

## 2.7 Rebuild the Service

From `infrastructure/docker/`, run:

```bash
docker compose -f docker-compose.yml -f docker-compose.observability.yml up -d --build <compose-service-name>
```

For example:

```bash
docker compose -f docker-compose.yml -f docker-compose.observability.yml up -d --build content-service
```

Replace the service name with the appropriate Compose service.

---

# Module-Specific Instructions

The following table identifies additional requirements and existing configurations for each module.

| Module | Additional instructions |
|---|---|
| API Gateway | Add Prometheus registry and both tracing dependencies. Because it uses reactive WebFlux, configure Reactor context propagation. |
| Identity | Check existing Spring Security configuration and permit Actuator endpoints. |
| Course Catalog | Follow standard configuration; check Kafka and security settings. |
| Content | Already has Actuator, Prometheus registry, endpoint exposure, a Prometheus security permission, and Kafka listener configuration. Add the two tracing dependencies and tracing YAML. Add Kafka observation to the existing listener configuration. |
| Enrollment/Assessment | Follow standard configuration; check Kafka and security settings. |
| Review | Follow standard configuration; check Kafka and security settings. |
| Notification/Reporting | Follow standard configuration; check Kafka and security settings. Enable both Kafka observation flags if Kafka is used. Pay particular attention to verifying trace propagation through event processing. |

### API Gateway: Additional Configuration

Because the API gateway uses reactive WebFlux, merge this into the existing `spring` section:

```yaml
spring:
  reactor:
    context-propagation: auto
```

This helps maintain tracing context across reactive execution.

### Content Service: Existing Configuration

Content Service already has several observability components configured.

Its remaining work includes:

- Adding `micrometer-tracing-bridge-otel`.
- Adding `opentelemetry-exporter-otlp`.
- Adding the tracing and logging YAML settings.
- Enabling Kafka observations in its existing listener configuration.

Avoid duplicating its existing Actuator, Prometheus, security, or Kafka configuration.

### Notification/Reporting Service: Additional Considerations

The notification-reporting-service uses port `8086`.

Its Prometheus target should be:

```yaml
- targets: ["notification-reporting-service:8086"]
  labels: { application: notification-reporting-service }
```

If it uses Kafka events, enable both Kafka observation settings.

Verify that traces are generated during event processing and investigate any trace gaps between the outbox relay and Kafka consumers.

---

# Part 3 — Verify Each Service

Every service owner must complete these checks before marking their service as finished.

First, send at least one real API request through the service, preferably through the API gateway.

Metrics, logs, and traces may not exist until actual requests have been processed.

## 3.1 Verify Prometheus Scraping

Open:

http://localhost:9090/targets

Find your service under `lms-services`.

**Expected result:** `UP`

If the target is DOWN, check:

- Service name.
- Internal port.
- Docker network.
- Actuator endpoint exposure.
- Spring Security permissions.

## 3.2 Verify Metrics

Open Grafana:

http://localhost:3001

Navigate to:

**Explore → Prometheus**

Run:

```promql
up{application="<service-name>"}
```

Example:

```promql
up{application="content-service"}
```

**Expected result:** `1`

## 3.3 Verify Logs in Loki

Navigate to:

**Explore → Loki**

Run:

```logql
{service="<service-name>"}
```

Example:

```logql
{service="content-service"}
```

**Expected result:**

- Log lines appear.
- Log lines contain trace IDs.
- Trace IDs correspond to requests made to the service.

**Important:** This query assumes Alloy maps Docker container metadata to a Loki label named `service`. Verify that mapping in `observability/alloy/config.alloy`.

Alloy currently collects Docker container logs. Services running directly from the IDE will not appear through this collection method.

## 3.4 Verify Traces in Tempo

Navigate to:

**Explore → Tempo → Search**

Search using your service name.

**Expected result:**

- At least one trace appears.
- The trace contains spans associated with the request.
- The service name is correctly identified.

## 3.5 Verify Log-to-Trace Linking

Once Grafana's Loki derived-field configuration is set up:

1. Open a log line in Loki.
2. Find its trace ID.
3. Click the TraceID link.
4. Verify that Grafana opens the corresponding trace in Tempo.

**Important:** This functionality requires a Loki derived-field configuration pointing to Tempo. It is not automatic simply because both data sources are connected.

---

# Part 4 — Reloading Prometheus

Whenever a service target is added or changed in `prometheus.yml`, validate the configuration before reloading.

### Step 1: Validate

```bash
docker exec prometheus promtool check config /etc/prometheus/prometheus.yml
```

Expected result:

```text
SUCCESS: ... is valid
```

### Step 2: Reload

On Windows PowerShell:

```powershell
curl.exe -X POST http://localhost:9090/-/reload
```

The Compose configuration already includes:

```yaml
- --web.enable-lifecycle
```

This enables the Prometheus reload endpoint.

There is no need to rebuild the monitoring stack when only changing Prometheus targets.

---

# Part 5 — Troubleshooting

| Problem | What to check |
|---|---|
| Prometheus target DOWN | Service name, internal port, Docker network, and whether the service is running |
| Prometheus returns 401/403 | Spring Security permit rules |
| Prometheus returns 404 | Actuator exposure and Prometheus registry dependency |
| No logs in Loki | Alloy configuration and whether the service runs in Docker |
| Empty trace IDs in logs | Logging pattern and whether an actual request was made |
| No traces in Tempo | OTLP dependencies, endpoint, and sampling configuration |
| Trace stops at gateway | Reactor context propagation |
| Trace stops at Kafka | Kafka observation settings and message context propagation |
| Grafana data source fails | Use Docker service names rather than `localhost` |
| Port already allocated | Another container or application is using the port |
| TraceID link does not work | Configure Loki derived fields pointing to Tempo |

---

This keeps the monitoring infrastructure centralized while allowing each service owner to implement and test observability independently.
