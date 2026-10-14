# ResearchLM Backend (Java 21 + Spring Boot 3.5)

Phase 3 scaffold for the enterprise Java backend migration.

## Included in this phase

- Spring Boot 3.5 + Java 21 Gradle Kotlin DSL setup
- Production-ready dependency baseline (JPA, Flyway, Security, Kafka, Redis, WebSocket, Actuator, OpenAPI, Spring AI, Qdrant)
- Environment profile configuration (`dev`, `prod`)
- Flyway baseline schema (`V1__init_schema.sql`)
- Dockerfile for backend service (non-root runtime hardening)
- Docker Compose stack for local infrastructure:
  - PostgreSQL
  - Redis
  - Kafka + Zookeeper
  - Qdrant
  - MinIO
  - Prometheus
  - Grafana (optional `full` profile)
- Testing setup:
  - JUnit 5 unit tests
  - Testcontainers integration test (PostgreSQL)
- CI workflow (`.github/workflows/backend-java-ci.yml`)
- Kubernetes manifests (`deploy/k8s`) ready for cluster deployment

## Quick start

### 1) Start infrastructure + backend

```bash
cd backend-java/docker
docker compose --env-file ../.env up --build
```

This starts the backend together with PostgreSQL, Redis, Kafka, Qdrant, MinIO,
and Prometheus. Put `OPENROUTER_API_KEY` in `backend-java/.env` before starting.
If OpenRouter is unavailable, `GEMINI_API_KEY` is used as the provider fallback.
Add `--profile full` to also start Grafana.

### 2) Run backend without Docker (optional)

```bash
cd backend-java
gradle bootRun
```

## API docs

- OpenAPI JSON: `http://localhost:8081/api/docs`
- Swagger UI: `http://localhost:8081/swagger-ui.html`
- Prometheus metrics: `http://localhost:8081/actuator/prometheus`

## Running tests

```bash
cd backend-java
# Unit tests
gradle clean test

# Integration tests with Testcontainers
action: set env RUN_TC_TESTS=true
RUN_TC_TESTS=true gradle test
```

## Kubernetes deploy

```bash
cd backend-java/deploy/k8s
kubectl apply -k .
# Apply real secret separately based on secret.example.yaml
```

## Notes

- Integration tests are gated behind `RUN_TC_TESTS=true`.
- Do not commit real secrets. Use `secret.example.yaml` as template only.
