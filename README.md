# ResearchLM

ResearchLM is a research workspace for turning web sources and documents into structured, cited answers. The repository contains a Next.js client, a Java/Spring Boot backend, and a lightweight FastAPI research-agent service.

## Repository layout

```text
client/       Next.js 15 web application, Prisma schema, and API routes
backend-java/ Java 21 / Spring Boot backend and production infrastructure
backend/      FastAPI research-agent service
```

The Java backend is the primary application backend. The FastAPI service remains available for the asynchronous research-agent API documented in [`backend/README.md`](backend/README.md).

## Prerequisites

- Node.js 20+ and pnpm 9+
- Java 21 and Gradle
- Docker Desktop (recommended for local PostgreSQL, Redis, Kafka, Qdrant, MinIO, and observability services)
- Python 3.11+ and `pip` when running the FastAPI service

## Quick start

### Web client

```bash
cd client
pnpm install
cp .env.example .env.local
pnpm prisma:generate
pnpm dev
```

The client runs at [http://localhost:3000](http://localhost:3000). Set `BACKEND_API_URL` and `BACKEND_API_KEY` in `client/.env.local` to connect it to the Java backend.

### Java backend

```bash
cd backend-java
cp .env.example .env
cd docker
docker compose --env-file ../.env up --build
```

The backend runs at [http://localhost:8081](http://localhost:8081). Its OpenAPI JSON, Swagger UI, and Prometheus endpoints are available at:

- `http://localhost:8081/api/docs`
- `http://localhost:8081/swagger-ui.html`
- `http://localhost:8081/actuator/prometheus`

See [`backend-java/README.md`](backend-java/README.md) for Gradle, testing, and Kubernetes commands.

### FastAPI research agent

```bash
cd backend
python -m venv .venv
# Windows: .venv\Scripts\activate
source .venv/bin/activate
pip install -e .
python server.py
```

The service runs at [http://localhost:8000](http://localhost:8000), with interactive documentation at `/docs` and `/redoc`. On Windows, activate the environment with `.venv\\Scripts\\Activate.ps1` instead of the `source` command.

## Configuration

Copy the relevant example environment file before starting a service:

- [`client/.env.example`](client/.env.example)
- [`backend-java/.env.example`](backend-java/.env.example)
- [`backend/.env.example`](backend/.env.example)

Keep real credentials out of Git. AI provider keys, storage credentials, database passwords, and internal API keys should only be supplied through local environment files or a deployment secret manager.

## Development checks

```bash
# Client
cd client
pnpm build

# Java backend unit tests
cd ../backend-java
gradle clean test

# Java integration tests, when Docker is available
RUN_TC_TESTS=true gradle test
```

## Deployment

The Java backend includes a Docker image, a local infrastructure stack under [`backend-java/docker`](backend-java/docker), and Kubernetes manifests under [`backend-java/deploy/k8s`](backend-java/deploy/k8s). Review the example Kubernetes secret before deploying and provide real values through your cluster's secret management system.

## License

See [`LICENSE`](LICENSE).
