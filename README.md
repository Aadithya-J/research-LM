# ResearchLM

Add links, files and notes to a notebook. ResearchLM writes a brief from them, prepares questions and answers, draws a topic map, records an audio overview, and answers your own questions about the material.

Built by Aadithya.

## Repository layout

```text
client/       Next.js 15 web app and its database schema
backend-java/ Java 21 / Spring Boot backend and production infrastructure
```

## Prerequisites

- Node.js 22 and pnpm 9
- Java 21 (Gradle is downloaded by the included wrapper)
- Docker Desktop (recommended for local PostgreSQL, Redis, Kafka, Qdrant, MinIO, and observability services)

## Quick start

### 1. Java backend

```bash
cd backend-java
cp .env.example .env
```

Set `BACKEND_API_KEY` and `JWT_SECRET` in `.env` (generate each with `openssl rand -base64 48`), plus `OPENROUTER_API_KEY` or `GEMINI_API_KEY` for AI output. Then start the stack:

```bash
cd docker
docker compose --env-file ../.env up --build
```

The backend runs at [http://localhost:8081](http://localhost:8081). Its OpenAPI JSON, Swagger UI, and Prometheus endpoints are available at:

- `http://localhost:8081/api/docs`
- `http://localhost:8081/swagger-ui.html`
- `http://localhost:8081/actuator/prometheus`

See [`backend-java/README.md`](backend-java/README.md) for Gradle, testing, and Kubernetes commands.

### 2. Web client

```bash
cd client
pnpm install
cp .env.example .env
pnpm db:generate
pnpm db:migrate
pnpm dev
```

Before running these, set `BETTER_AUTH_SECRET`, and set `BACKEND_API_KEY` to the same value as in `backend-java/.env`. The client runs at [http://localhost:3000](http://localhost:3000). File uploads also need the `R2_*` settings.

## Configuration

Copy the relevant example environment file before starting a service:

- [`client/.env.example`](client/.env.example)
- [`backend-java/.env.example`](backend-java/.env.example)

Keep real credentials out of Git. AI provider keys, storage credentials, database passwords, and internal API keys should only be supplied through local environment files or a deployment secret manager.

## Development checks

```bash
# Client
cd client
pnpm lint
pnpm typecheck
pnpm build

# Java backend unit tests
cd ../backend-java
./gradlew clean test

# Java integration tests, when Docker is available
RUN_TC_TESTS=true ./gradlew test
```

## Deployment

The Java backend includes a Docker image, a local infrastructure stack under [`backend-java/docker`](backend-java/docker), and Kubernetes manifests under [`backend-java/deploy/k8s`](backend-java/deploy/k8s). Review the example Kubernetes secret before deploying and provide real values through your cluster's secret management system.

## License

MIT. See [`LICENSE`](LICENSE).
