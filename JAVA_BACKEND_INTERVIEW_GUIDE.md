# ResearchLM Java Backend: Complete Interview Guide

> Scope: this document explains the Java application in `backend-java/`. The Python implementation is intentionally excluded. The Next.js client is mentioned only where the Java service exposes a compatibility boundary or returns data consumed by the UI.

## 1. The 30-second interview answer

ResearchLM is an AI-powered research notebook backend. A user authenticates, creates a project, and creates a notebook containing a topic, URLs, manual text, or uploaded-source metadata. The Java Spring Boot service validates the request, stores the notebook and sources in PostgreSQL, and creates an asynchronous workflow record.

The workflow is processed by a scheduled dispatcher. `AgentWorkflowEngine` chooses a fixed plan for the workflow type and executes specialized research agents: planning, web search, scraping, cleaning, chunking/embedding, analysis, summary, FAQ, mindmap, citation, or chat answering. Each agent receives JSON input plus shared notebook context and returns a JSON result. Results are kept in workflow memory, execution attempts are persisted for observability, and final artifacts are stored in PostgreSQL. Qdrant is used for semantic retrieval during chat; PostgreSQL lexical search is the fallback.

The application uses JWT access tokens and hashed, rotating refresh tokens for its own REST API. It also has internal API-key-protected compatibility endpoints for the Next.js BFF. Long-running processing runs asynchronously on virtual threads, workflow progress is published through Kafka, and authorized browser clients receive progress over STOMP WebSockets. Audio overviews use a generated transcript, TTS, and MinIO/S3-compatible object storage.

## 2. What the Java service is responsible for

The Java service is a Spring Boot 3.5 application compiled for Java 21. It provides:

- authentication and token lifecycle;
- projects, notebooks, sources, chats, and workflow APIs;
- persistence and database migrations;
- asynchronous workflow dispatch and multi-agent execution;
- web search and URL fetching;
- AI text generation with provider fallback;
- chunking, embeddings, Qdrant indexing, and retrieval;
- summary, FAQ, mindmap, citation, podcast, and answer generation;
- audio synthesis and object storage;
- progress events, WebSocket delivery, metrics, health checks, caching, and rate limiting;
- migration-time synchronization to a separate client/BFF database.

The service does not make the HTTP request wait for the research pipeline. The request creates a durable workflow and returns a queue/accepted response. A separate scheduled worker later processes it.

## 3. High-level architecture

```mermaid
flowchart LR
    Browser[Browser / Next.js client]
    BFF[Next.js BFF or direct API client]
    Java[Spring Boot Java 21 service\nPort 8081]
    Auth[JWT + refresh token security]
    API[REST controllers\nValidation + DTOs]
    App[Application services\ntransactions + authorization]
    DB[(PostgreSQL\nJPA entities + Flyway)]
    Redis[(Redis\ncache + rate limits)]
    Dispatch[WorkflowDispatchWorker\nDB polling + atomic claim]
    Engine[AgentWorkflowEngine\nretry + timeout + memory]
    Agents[Research agents\nsearch / scrape / analyze / output]
    AI[AiTextService\nOpenRouter -> Gemini -> local fallback]
    Embed[TextEmbeddingService\nOpenAI-compatible -> hashing fallback]
    Qdrant[(Qdrant\nvector collection)]
    Search[Brave / SerpAPI / DuckDuckGo]
    TTS[LemonFox or espeak-ng]
    Minio[(MinIO / S3-compatible storage)]
    Outbox[Outbox event table]
    Kafka[(Kafka topic\nworkflow.events)]
    WS[STOMP WebSocket\n/ws -> /topic/...]
    ClientDB[(Optional client/BFF PostgreSQL)]

    Browser --> BFF
    BFF --> Java
    Browser -->|direct authenticated REST| Java
    Java --> Auth
    Java --> API --> App
    App --> DB
    App --> Redis
    App --> Outbox
    Outbox -->|scheduled publisher| Kafka
    DB --> Dispatch
    Dispatch --> Engine
    Engine --> Agents
    Agents --> AI
    Agents --> Search
    Agents --> Embed
    Embed --> Qdrant
    Agents --> Qdrant
    Engine --> DB
    Engine --> TTS --> Minio
    Engine -->|progress| Kafka
    Kafka --> WS
    WS --> Browser
    Engine -. optional migration mirror .-> ClientDB
```

### Important architecture distinction

There are two asynchronous mechanisms:

1. **Workflow execution:** `WorkflowDispatchWorker` polls PostgreSQL for `PENDING` rows and atomically changes one to `RUNNING`. This is the actual job dispatch mechanism in the current Java code.
2. **Progress/event delivery:** `OutboxPublisherWorker` and `WorkflowRealtimePublisher` publish events to Kafka. `WorkflowKafkaConsumer` consumes them and broadcasts progress to WebSocket subscribers. Kafka is not currently the worker that executes the workflow.

That distinction is worth saying in an interview because the project contains Kafka but the processing worker is database-backed.

## 4. Technology stack and why each part is used

| Technology | Where it appears | Purpose |
|---|---|---|
| Java 21 | Gradle toolchain, Docker image | Language/runtime; virtual threads are used for workflow tasks |
| Spring Boot 3.5 | `build.gradle.kts`, `ResearchLmApplication` | Application bootstrap, dependency injection, web server, configuration |
| Spring MVC | Controllers under `*.api` | REST endpoints and JSON serialization |
| Jakarta Validation | Controller records with `@NotBlank`, `@Size`, etc. | Request validation before service logic |
| Spring Security | `SecurityConfig`, JWT filter, method security | Stateless JWT protection and role checks |
| JJWT | `JwtService` | Signs and validates HMAC JWT access tokens |
| BCrypt | `SecurityConfig`, `AuthService` | Password hashing and verification |
| Spring Data JPA/Hibernate | Entities and repositories | Object-relational mapping and repository queries |
| PostgreSQL | Flyway migrations and datasource | System of record for users, notebooks, workflows, outputs, and messages |
| Flyway | `db/migration/V1__init_schema.sql`, `V2__notebook_outputs.sql` | Versioned schema creation; Hibernate is set to `validate`, not create tables |
| Redis | `CacheConfig`, `RateLimitingFilter` | Notebook cache and per-minute rate-limit counters |
| Kafka | `OutboxPublisherWorker`, realtime publisher/consumer | Durable-ish event publication and multi-instance progress fan-out |
| STOMP WebSocket | `WebSocketConfig` | Browser subscription to notebook/workflow progress |
| Qdrant | `QdrantVectorStoreService` | Vector storage and semantic nearest-neighbor retrieval |
| OpenAI-compatible embeddings | `TextEmbeddingService` | Converts chunks and questions to vectors |
| OpenRouter/Gemini | `AiTextService` | Structured LLM generation for research artifacts and chat |
| Brave/SerpAPI/DuckDuckGo | `WebSearchAgent` | Search provider chain |
| Java `HttpClient` | AI, search, scraping, Qdrant, TTS integrations | Outbound HTTP calls |
| MinIO SDK | `MinioObjectStorageService` | Stores generated audio; production can use S3-compatible storage |
| LemonFox/espeak-ng | `AudioGenerationService` | TTS provider chain |
| Micrometer/Prometheus/Actuator | Gradle dependency and application config | Health, metrics, and operational visibility |
| Docker Compose | `backend-java/docker/docker-compose.yml` | Local PostgreSQL, Redis, Kafka, Qdrant, MinIO, Prometheus, and optional Grafana |
| Kubernetes | `deploy/k8s` | Cluster deployment, service exposure, health probes, and HPA |
| JUnit 5/Mockito/Testcontainers | `src/test/java` | Unit and PostgreSQL integration tests |

## 5. Application startup: from `main()` to a running service

1. `com.researchlm.ResearchLmApplication.main()` sets the JVM default timezone to UTC and calls `SpringApplication.run(...)`.
2. `@SpringBootApplication` enables component scanning beginning at `com.researchlm`, auto-configuration, and configuration binding.
3. `@EnableScheduling` activates scheduled methods such as workflow dispatch, outbox publication, and optional client reconciliation.
4. Spring creates beans for controllers, services, repositories, filters, agents, integrations, and configuration classes through constructor injection.
5. `application.yml` selects the active profile from `SPRING_PROFILES_ACTIVE`, defaulting to `dev`.
6. Flyway runs migrations from `classpath:db/migration`.
7. Hibernate validates the mapped entities against the migrated schema because `spring.jpa.hibernate.ddl-auto=validate`.
8. The embedded web server listens on `APP_PORT`, defaulting to `8081`.
9. Redis, Kafka, Qdrant, and MinIO clients are configured from environment variables. They are runtime dependencies for the relevant features; some code has graceful fallbacks when a provider is unavailable.

The application also exposes:

- `/api/health` for the compatibility liveness contract;
- `/actuator/health`, `/actuator/info`, `/actuator/prometheus`, and metrics endpoints;
- `/api/docs` for OpenAPI JSON;
- `/swagger-ui.html` for Swagger UI;
- `/ws` for STOMP WebSocket connections.

## 6. The request pipeline

For a normal authenticated REST request, the path is:

```text
HTTP request
  -> JwtAuthenticationFilter reads Authorization: Bearer <token>
  -> JwtService verifies signature, expiry, subject, and role
  -> RateLimitingFilter increments a Redis bucket
  -> Spring Security authorizes the URL
  -> @PreAuthorize checks the controller role
  -> Controller validates JSON and extracts CurrentUser
  -> Application service enforces business rules in a transaction
  -> Repository performs JPA/SQL work
  -> Mapper converts entities to DTO records
  -> JSON HTTP response
```

The internal BFF routes are different: Spring URL authorization permits them, but the controller explicitly calls `InternalApiKeyGuard`. This supports a migration where the Next.js session and Java JWT session are separate.

## 7. Authentication and authorization flow

### Registration

`POST /api/v1/auth/register` accepts email, password, and display name. `AuthService` normalizes the email to lowercase, checks uniqueness, BCrypt-hashes the password, saves a `UserEntity` with role `USER`, then issues:

- a short-lived signed JWT access token;
- a random refresh token whose SHA-256 hash is stored in `refresh_tokens`;
- an `AuthResponse` containing both tokens and user details.

The raw refresh token is returned only to the client. The database stores the hash, not the raw secret.

### Login

`POST /api/v1/auth/login` finds a non-deleted user, checks `active`, verifies the password with BCrypt, updates `lastLoginAt`, and issues a new access/refresh-token pair.

### Access-token validation

The client sends `Authorization: Bearer <JWT>`. `JwtAuthenticationFilter` calls `JwtService.parseClaims()`. The JWT subject becomes a `UUID` principal, and the `role` claim becomes a Spring authority such as `ROLE_USER`. Invalid tokens clear the context and protected endpoints return `401`.

`JwtService` requires `JWT_SECRET` to be Base64-decoded to at least 256 bits. The default access-token lifetime is 30 minutes.

### Refresh-token rotation

`POST /api/v1/auth/refresh` atomically consumes the old token using `RefreshTokenRepository.revokeIfActive(...)`, checks expiry/revocation, then issues a new pair. This prevents two concurrent refresh requests from successfully reusing the same refresh token. The default refresh lifetime is 14 days.

### Logout

`POST /api/v1/auth/logout` revokes the supplied refresh token. The current access JWT remains valid until its expiration because the service is stateless.

### Roles and ownership

Research controllers use `@PreAuthorize("hasAnyRole('USER','ADMIN')")`. Services also query by both resource ID and owner ID, for example `findByIdAndOwnerIdAndDeletedAtIsNull(...)`. This is defense in depth: a valid user cannot fetch another user's notebook merely by guessing its UUID.

### Internal API key path

`/api/research/**` and `/api/chat/message` are permitted by the Spring URL rules because they are not authenticated with Java JWTs. Their controllers call `InternalApiKeyGuard`, which checks `X-Internal-Api-Key` or a bearer-style header against `BACKEND_API_KEY` using constant-time comparison.

## 8. REST API map

### Public authentication API

| Method | Path | Main code path | Result |
|---|---|---|---|
| POST | `/api/v1/auth/register` | `AuthController -> AuthService.register` | `201 AuthResponse` |
| POST | `/api/v1/auth/login` | `AuthController -> AuthService.login` | `200 AuthResponse` |
| POST | `/api/v1/auth/refresh` | `AuthController -> AuthService.refresh` | `200 AuthResponse` |
| POST | `/api/v1/auth/logout` | `AuthController -> AuthService.logout` | `200 {success:true}` |
| GET | `/api/v1/auth/me` | `AuthController -> AuthService.me` | Current user; JWT required |

### Project API

| Method | Path | Behavior |
|---|---|---|
| POST | `/api/v1/projects` | Creates a private project by default |
| GET | `/api/v1/projects?page=0&size=20` | Owner-scoped offset pagination |
| GET | `/api/v1/projects/{projectId}` | Gets an owner-scoped project |
| DELETE | `/api/v1/projects/{projectId}` | Soft-deletes project and its active notebooks |

### Notebook API

| Method | Path | Behavior |
|---|---|---|
| POST | `/api/v1/notebooks` | Creates notebook, sources, chat, and queues `NOTEBOOK_RESEARCH` |
| GET | `/api/v1/notebooks?projectId=&cursor=&size=20` | Owner-scoped cursor pagination |
| GET | `/api/v1/notebooks/{notebookId}` | Gets notebook, sources, summary, mindmap, audio URL, and FAQs |
| PATCH | `/api/v1/notebooks/{notebookId}/sources` | Soft-deletes old active sources, saves new ones, queues research |
| POST | `/api/v1/notebooks/{notebookId}/retry` | Requeues research using existing topic/sources |
| POST | `/api/v1/notebooks/{notebookId}/mindmap` | Queues `GENERATE_MINDMAP` |
| POST | `/api/v1/notebooks/{notebookId}/audio-overview` | Queues `GENERATE_AUDIO_OVERVIEW` |
| DELETE | `/api/v1/notebooks/{notebookId}` | Soft-deletes notebook |

The notebook list uses a cursor containing `updatedAt` and `id`, ordered by `updatedAt DESC, id DESC`. The extra `size + 1` query determines `hasMore` without a count query.

### Chat API

| Method | Path | Behavior |
|---|---|---|
| GET | `/api/v1/chats/notebook/{notebookId}` | Returns ordered messages |
| POST | `/api/v1/chats/messages` | Saves user message and queues `CHAT_ANSWER`; returns `201` immediately |

### Workflow API

| Method | Path | Behavior |
|---|---|---|
| GET | `/api/v1/workflows/notebook/{notebookId}` | Lists owner-scoped workflow executions |
| GET | `/api/v1/workflows/notebook/{notebookId}/latest` | Returns latest workflow |

### Compatibility API

These endpoints preserve a contract needed by the existing BFF during migration. The Java code behind them is still fully Java code.

| Method | Path | Security | Behavior |
|---|---|---|---|
| POST | `/api/research` | Internal API key | Creates/reuses a fixed-system notebook and queues research |
| GET | `/api/research/{taskId}` | Internal API key | Returns task status and completed result |
| POST | `/api/research/mindmap/{notebookId}` | Internal API key | Queues mindmap workflow |
| POST | `/api/research/audio-overview/{notebookId}` | Internal API key | Queues audio workflow |
| POST | `/api/chat/message` | Internal API key | Synchronous retrieval + AI answer; saves both messages |

## 9. Main product flow: create a notebook and complete research

### Step 1: request enters the Java API

The direct Java route is `POST /api/v1/notebooks`. The request includes:

```json
{
  "projectId": "<project-uuid>",
  "title": "Optional title",
  "topic": "A topic to research",
  "sources": [
    {
      "sourceType": "URL",
      "sourceUrl": "https://example.com/article",
      "sourceLabel": "Article",
      "sourceContent": null,
      "metadata": {}
    }
  ]
}
```

Validation happens at the controller boundary and again in `NotebookApplicationService`. The service requires a topic or at least one source, limits the number of sources to 100, removes duplicate source keys, validates HTTP(S) URLs, and requires content for manual sources.

### Step 2: transactional creation

`NotebookApplicationService.createNotebook()`:

1. verifies the project belongs to the current user;
2. creates `ResearchNotebookEntity` with `IN_QUEUE` status;
3. persists `ResearchSourceEntity` rows;
4. creates one `ChatEntity` for the notebook;
5. calls `WorkflowApplicationService.start(...)` with `NOTEBOOK_RESEARCH`;
6. returns the notebook view immediately.

`WorkflowApplicationService.start()` saves a `WorkflowExecutionEntity` with status `PENDING`, then saves an `OutboxEventEntity` with `workflow.started` and a progress payload. The workflow has not run yet.

### Step 3: scheduled dispatch

Every three seconds by default, `WorkflowDispatchWorker.dispatchPendingWorkflows()`:

1. reads non-deleted `PENDING` workflow rows;
2. uses an in-memory `inFlight` set to avoid duplicate work within the same process;
3. obtains a semaphore permit, default maximum concurrency 4;
4. calls `WorkflowApplicationService.claimPending(...)`;
5. that repository method executes a conditional update from `PENDING` to `RUNNING`;
6. only the process that updates one row successfully submits it to the virtual-thread executor;
7. `AgentWorkflowEngine.execute(...)` performs the actual work.

The conditional database update is the important multi-instance safety mechanism. If two pods see the same row, only one can claim it.

### Step 4: build the initial context

`AgentWorkflowEngine.buildInitialInput()` combines:

- workflow metadata, if any;
- notebook topic;
- active sources, normalized into JSON objects with `type`, `url`, `label`, and `content`.

The engine stores this original input as `NOTEBOOK_CONTEXT` in the workflow memory. Each agent receives the previous agent's output as `context.input()`, while later agents can still read the original notebook context from `context.memory()`.

That separate context is important: if every step only received the previous output, later steps could lose the source content after a small intermediate JSON response.

### Step 5: execute the plan

The plan is selected by `AgentPlanFactory`:

| Workflow type | Agent order | Timeouts |
|---|---|---|
| `NOTEBOOK_RESEARCH` | `RESEARCH_PLANNER -> WEB_SEARCH -> WEB_SCRAPING -> CONTENT_CLEANING -> EMBEDDING -> RESEARCH_ANALYST -> SUMMARY -> FAQ -> MINDMAP -> CITATION -> COORDINATOR` | 30s-120s per step |
| `CHAT_ANSWER` | `RETRIEVER -> ANSWER_GENERATOR` | 30s, 60s |
| `GENERATE_AUDIO_OVERVIEW` | `PODCAST -> COORDINATOR` | 90s, 20s |
| `GENERATE_MINDMAP` | `MINDMAP -> COORDINATOR` | 90s, 20s |

Each plan step has `AgentType`, a maximum of two attempts for most agents, and a timeout in milliseconds. The engine creates an `AgentExecutionEntity` before each attempt, runs the agent with `CompletableFuture.orTimeout(...)`, saves completed or failed output, and retries failures until attempts are exhausted.

### Step 6: finish or fail

On success the engine:

1. optionally appends a chat assistant message;
2. converts podcast transcript to audio for audio workflows;
3. persists summary, mindmap, FAQs, audio metadata, and transcript;
4. optionally mirrors outputs to the client database;
5. marks workflow `COMPLETED`;
6. marks notebook `PROCESSED`;
7. publishes a completion event;
8. clears in-memory workflow memory.

On failure it:

1. marks workflow `FAILED` with the error message;
2. marks notebook `ERROR`;
3. publishes a failed progress event;
4. marks derived client fields as `ERROR` for audio or mindmap when client synchronization is enabled;
5. clears workflow memory.

Progress publication is best effort. Kafka failure is logged and does not turn an otherwise successful workflow into a failed workflow.

## 10. Agent-by-agent explanation

### `RESEARCH_PLANNER`

Implemented in `ResearchPlannerAgent`. It is deterministic in the current code. It reads the topic from notebook context and creates up to three queries:

- the topic;
- `<topic> latest research`;
- `<topic> primary sources`.

If there is no topic, it returns a message saying the workflow will use existing sources.

### `WEB_SEARCH`

Implemented in `WebSearchAgent`.

Provider order:

1. Brave, if `BRAVE_SEARCH_API_KEY` exists;
2. SerpAPI, if Brave is unavailable and `SERPAPI_API_KEY` exists;
3. DuckDuckGo HTML search otherwise.

It deduplicates HTTP URLs, searches at most three queries, caps results using `SEARCH_MAX_RESULTS`, and returns normalized `links` containing title, URL, and optional description. Search failure is treated as additive: the agent returns an empty links array and the workflow can continue using supplied sources.

### `WEB_SCRAPING`

Implemented in `WebScrapingAgent` using Java's `HttpClient`.

It preserves user-provided sources, fetches URL sources with missing content, and also fetches links from `WEB_SEARCH`. It follows at most three redirects and only accepts `http`/`https` URLs. It rejects localhost, `.local`, loopback, link-local, site-local, multicast, and other private addresses to reduce SSRF risk. It accepts textual content types, removes scripts/styles/tags, collapses whitespace, and caps each source at 200,000 characters.

### `CONTENT_CLEANING`

Implemented in `ContentCleaningAgent`. It removes null characters, collapses whitespace, trims content, and returns a cleaned `sources` array. It does not discard the source metadata.

### `EMBEDDING`

Implemented in `EmbeddingAgent`.

1. Reads source content from the current input or earlier workflow memory.
2. Splits content into fixed 4,000-character chunks.
3. Estimates token count as approximately `characters / 4`.
4. Saves active `ResearchChunkEntity` rows in PostgreSQL.
5. Soft-deletes old chunks for that notebook.
6. Calls `QdrantVectorStoreService.replaceNotebookChunks(...)` when Qdrant is enabled.

The chunk metadata includes chunk index, source type, and source URL.

### `RESEARCH_ANALYST`

Implemented in `ResearchAnalystAgent`. It concatenates readable source content into a research string and asks `AiTextService` for structured, evidence-based findings. It passes the notebook context and current memory, so the model can use both source material and intermediate results.

### `SUMMARY`, `FAQ`, `MINDMAP`, `CITATION`, `ANSWER_GENERATOR`, and `COORDINATOR`

These classes are small Spring components that extend `AbstractTemplateAgent`. The base class builds a generic payload containing workflow type, notebook ID, current input, notebook context, memory, memory keys, and agent type, then delegates to `AiTextService`.

The prompt behavior is selected in `AiTextService` based on `agentType`:

- `SUMMARY` asks for top-level `summary` markdown;
- `FAQ` asks for top-level `faqs` array of question/answer objects;
- `MINDMAP` asks for a nested `mindmap` tree;
- `CITATION` currently uses the generic structured path and does not have custom persistence logic in the engine;
- `ANSWER_GENERATOR` asks for a top-level `answer` based on retrieved passages;
- `COORDINATOR` uses the generic assistant prompt and currently acts as a final workflow stage rather than a separate orchestration engine.

The current workflow persistence explicitly consumes `SUMMARY`, `FAQ`, and `MINDMAP`. The `CitationEntity` and `CitationRepository` are present in the data model, but the current engine does not inject `CitationRepository` or save citation-agent output into that table. This is an important implementation-status detail to explain honestly if asked.

### `RETRIEVER`

Implemented in `RetrieverAgent`. It extracts the question from the current JSON input, calls `ResearchRetrieverService.search(...)`, and returns relevant passages with scores and source URLs/titles. If no vector result exists, it falls back to active source content in PostgreSQL.

### `PODCAST`

Implemented in `PodcastAgent`.

1. Reads all notebook chunks through `ResearchRetrieverService.all(...)`.
2. Falls back to raw notebook source content if no chunks are available.
3. Caps research text at 80,000 characters.
4. Asks the AI provider for a 4-5 minute transcript using Michael as host and Sarah as expert.
5. If no AI provider is configured, returns a deterministic transcript containing an introduction and source text.

The podcast agent creates text only. `AudioGenerationService` later converts that transcript to audio.

## 11. AI generation and fallback chain

`AiTextService` centralizes text-generation behavior.

```text
OpenRouter configured?
  yes -> call /chat/completions
          success -> parse JSON
          failure + Gemini configured -> call Gemini
          failure + no Gemini -> throw
  no  -> Gemini configured?
            yes -> call generateContent
            no  -> local deterministic fallback response
```

The service builds a system prompt from the agent type and a bounded user prompt from input, notebook context, memory, and the agent's instruction. The total prompt is capped at 120,000 characters. It removes Markdown code fences around JSON and normalizes plain-text model responses into an expected shape such as `{ "summary": "..." }`, `{ "faqs": [...] }`, or `{ "answer": "..." }`.

The local fallback is not a real LLM. It creates extractive summaries, FAQs, mindmap data, and chat answers from available source text. That allows the local stack to remain usable without an API key, but output quality is lower than a configured provider.

## 12. Embeddings, vector search, and chat retrieval

### Embedding provider chain

`TextEmbeddingService` uses an OpenAI-compatible `/embeddings` endpoint when `OPENAI_API_KEY` is configured. Default model is `text-embedding-3-small`, default dimensionality is 1536, and the vector is normalized.

If the provider is absent or fails, the service creates a deterministic local hashing vector: normalized tokens are mapped into fixed dimensions using Java hash codes. This is useful for local development, but it is a lexical approximation, not a semantic model.

### Qdrant indexing

`QdrantVectorStoreService` is a small REST client rather than relying on Spring AI's automatic Qdrant configuration. The application explicitly excludes `QdrantVectorStoreAutoConfiguration` and manages a collection named `notebook_sources` by default.

On first use, it creates a Cosine-distance collection with the configured vector dimension and a keyword index on `notebook_id`. Each point contains:

- the chunk UUID;
- the embedding vector;
- notebook ID;
- chunk content;
- chunk index and source metadata;
- source URL when available.

Search always filters by notebook ID, so one notebook's passages cannot be returned for another notebook's question.

### Retrieval fallback

`ResearchRetrieverService.search(...)` first asks Qdrant for top-K results, default 8. If Qdrant is disabled, unavailable, or returns no results, it loads PostgreSQL chunks and scores them by overlap between normalized query tokens and chunk tokens. If no chunks exist, `RetrieverAgent` falls back to raw `research_sources` content.

### Asynchronous direct chat

`POST /api/v1/chats/messages`:

1. validates notebook ownership;
2. locks or creates the notebook's chat row;
3. appends a `USER` message with the next sequence number;
4. creates a `CHAT_ANSWER` workflow with metadata containing chat ID, message ID, sequence, and question;
5. returns the user message immediately.

The workflow engine then runs `RETRIEVER -> ANSWER_GENERATOR`. When finished, it extracts `answer`, `response`, or `result` from the generated JSON and appends an `ASSISTANT` message.

### Synchronous internal chat

`POST /api/chat/message` is designed for the BFF contract. It requires the internal API key and expects a `messages` array whose last message has role `user`.

`ChatApplicationService.answerInternalMessage(...)`:

1. finds or creates the chat using the fixed system user;
2. saves the user message;
3. retrieves relevant chunks, then raw sources if necessary;
4. keeps the last ten history messages;
5. loads the stored notebook summary;
6. calls `AiTextService.generateChatResponse(...)` synchronously;
7. saves the assistant message;
8. returns the answer in the same HTTP response.

This route bypasses the asynchronous `CHAT_ANSWER` workflow because the BFF expects an answer immediately.

## 13. Summary, FAQ, mindmap, and audio output persistence

The final workflow memory is a map keyed by agent type, for example:

```text
NOTEBOOK_CONTEXT -> original topic and source JSON
WEB_SEARCH       -> normalized links
WEB_SCRAPING     -> fetched/normalized sources
EMBEDDING        -> chunk/vector counts
SUMMARY          -> summary text
FAQ              -> faqs array
MINDMAP          -> mindmap JSON tree
PODCAST          -> transcript and eventually audioOverviewUrl
```

`AgentWorkflowEngine.persistWorkflowOutputs(...)`:

- upserts one active `NotebookOutputEntity` per notebook;
- saves summary text;
- stores mindmap JSON in `notebook_outputs` and creates a `MindmapEntity` record;
- replaces active FAQs with newly generated FAQ rows;
- creates an `AudioOverviewEntity` with URL, storage provider, and transcript;
- soft-deletes previous derived artifacts before saving replacements.

The API mapper combines `NotebookOutputEntity` and `FaqEntity` into one `NotebookDtos.OutputView`, so the client sees a single output object.

## 14. Audio overview flow

```text
GENERATE_AUDIO_OVERVIEW workflow
  -> PodcastAgent creates transcript
  -> AgentWorkflowEngine calls AudioGenerationService
  -> LemonFox TTS when configured, otherwise local espeak-ng
  -> MinioObjectStorageService uploads MP3/WAV
  -> public object URL is added to podcast JSON
  -> NotebookOutputEntity + AudioOverviewEntity are saved
  -> client receives audioOverviewUrl
```

`AudioGenerationService` accepts either a textual transcript or an array of `{name, transcript}` segments. It joins speaker names and text, generates bytes, uploads them under an `audios/<notebook>_audio_overview_<random>.<extension>` key, and returns the URL.

`MinioObjectStorageService` lazily creates the bucket and sets a public-read object policy. That is convenient for local browser playback; production should use a CDN or signed URLs rather than an unrestricted public bucket.

## 15. Realtime workflow progress

`WorkflowProgressEvent` contains:

```text
workflowId, notebookId, status, stage, message, timestamp
```

`WorkflowRealtimePublisher.publish(...)` serializes the event and sends it to the Kafka topic configured by `KAFKA_TOPIC_WORKFLOW_EVENTS`, default `workflow.events`.

`WorkflowKafkaConsumer` receives the event on every application instance using a realtime consumer group and calls `publishToWebSocket(...)`. The publisher sends to:

- `/topic/notebooks/{notebookId}/progress`;
- `/topic/workflows/{workflowId}`.

The browser connects to `/ws` using STOMP and supplies a JWT in the CONNECT headers. `WebSocketAuthInterceptor` authenticates CONNECT and checks ownership on SUBSCRIBE. A user can subscribe to a notebook only if the notebook belongs to them, and can subscribe to a workflow only if its notebook belongs to them.

## 16. Database model

### Relationship view

```mermaid
erDiagram
    USERS ||--o{ PROJECTS : owns
    USERS ||--o{ RESEARCH_NOTEBOOKS : owns
    USERS ||--o{ REFRESH_TOKENS : receives
    PROJECTS ||--o{ RESEARCH_NOTEBOOKS : contains
    RESEARCH_NOTEBOOKS ||--o{ RESEARCH_SOURCES : has
    RESEARCH_NOTEBOOKS ||--o{ RESEARCH_DOCUMENTS : has
    RESEARCH_DOCUMENTS ||--o{ RESEARCH_CHUNKS : splits_into
    RESEARCH_NOTEBOOKS ||--o{ RESEARCH_CHUNKS : scopes
    RESEARCH_CHUNKS ||--o{ EMBEDDINGS : represented_by
    RESEARCH_NOTEBOOKS ||--|| CHATS : has
    CHATS ||--o{ MESSAGES : contains
    RESEARCH_NOTEBOOKS ||--o{ WORKFLOW_EXECUTIONS : runs
    WORKFLOW_EXECUTIONS ||--o{ AGENT_EXECUTIONS : contains
    RESEARCH_NOTEBOOKS ||--|| NOTEBOOK_OUTPUTS : summarizes
    RESEARCH_NOTEBOOKS ||--o{ FAQS : generates
    RESEARCH_NOTEBOOKS ||--o{ MINDMAPS : generates
    RESEARCH_NOTEBOOKS ||--o{ AUDIO_OVERVIEWS : generates
    RESEARCH_NOTEBOOKS ||--o{ CITATIONS : cites
    RESEARCH_NOTEBOOKS ||--o{ NOTEBOOK_TAGS : tagged
    TAGS ||--o{ NOTEBOOK_TAGS : applied
    WORKFLOW_EXECUTIONS ||--o{ OUTBOX_EVENTS : emits
```

### Shared persistence behavior

Most research entities extend `AuditableSoftDeleteEntity`, which provides:

- UUID primary key;
- `createdAt`, `updatedAt`;
- `deletedAt` for soft deletion;
- `createdBy`, `updatedBy`;
- optimistic-locking `version`.

The code deliberately includes `deletedAtIsNull` in repository method names. Soft deletion is therefore an application-level visibility rule, not a physical delete.

### Core tables and Java entities

| Table/entity | Important contents and role |
|---|---|
| `users` / `UserEntity` | Email, BCrypt password hash, display name, role, active flag, login time |
| `refresh_tokens` / `RefreshTokenEntity` | SHA-256 token hash, expiry, revocation, user agent, IP |
| `projects` / `ProjectEntity` | Owner, name, description, visibility |
| `research_notebooks` / `ResearchNotebookEntity` | Project, owner, title, topic, processing status/message |
| `research_sources` / `ResearchSourceEntity` | URL/manual/upload type, URL, label, content, JSON metadata |
| `research_documents` / `ResearchDocumentEntity` | File metadata, storage key/URL, parse status, parsed markdown |
| `research_chunks` / `ResearchChunkEntity` | Notebook/document scope, chunk index, token estimate, content, metadata |
| `embeddings` / `EmbeddingEntity` | Provider/model/vector ID/dimensions; schema support for embedding records |
| `chats` / `ChatEntity` | One chat thread per notebook |
| `messages` / `MessageEntity` | Chat role, content, sequence number, JSON metadata |
| `research_sessions` / `ResearchSessionEntity` | Generic session type/status/timestamps/metadata; repository exists for future/session workflows |
| `workflow_executions` / `WorkflowExecutionEntity` | Workflow type, status, lifecycle timestamps, error, metadata |
| `agent_executions` / `AgentExecutionEntity` | Per-agent stage, attempt, timeout, input/output JSON, error |
| `outbox_events` / `OutboxEventEntity` | Event type, aggregate, JSON payload, publishing status/retry lease |
| `notebook_outputs` / `NotebookOutputEntity` | One current summary, mindmap JSON, and audio URL per notebook |
| `faqs` / `FaqEntity` | Question, answer, display position |
| `mindmaps` / `MindmapEntity` | Versioned mindmap payload and status |
| `audio_overviews` / `AudioOverviewEntity` | Transcript JSON, storage provider, audio URL, status |
| `citations` / `CitationEntity` | Optional message/chunk/source references, title, URL, quote |
| `tags` / `TagEntity` | Global tag name/color |
| `notebook_tags` / `NotebookTagEntity` | Many-to-many join; `NotebookTagId` is the composite embedded key |
| `api_keys` / `ApiKeyEntity` | User/provider/key-name/encrypted secret/active state |
| `settings` / `SettingEntity` | Per-user JSON configuration by key |

The migration schema creates more tables than the current REST surface uses. That is normal for a staged migration/scaffold: entities and repositories for documents, sessions, citations, tags, API keys, and settings are present even though their feature endpoints are not implemented in this slice.

## 17. Package and file-by-file map

There are 142 Java files under `src/main/java` and 4 test files. The following map describes every Java file and the content/responsibility of each.

### Root application

| File | Contents |
|---|---|
| `src/main/java/com/researchlm/ResearchLmApplication.java` | Spring Boot entry point; sets UTC timezone; enables scheduled jobs. |

### `agent/domain`

| File | Contents |
|---|---|
| `AgentType.java` | Enum of all agent types: planner, search, scraping, cleaning, embedding, analysis, output, retrieval, answer, coordinator. |
| `AgentStep.java` | Immutable record containing agent type, max attempts, and timeout. |
| `AgentPlan.java` | Immutable list of `AgentStep` values. |
| `AgentExecutionContext.java` | Immutable runtime context: workflow ID, notebook ID, workflow type, current JSON input, and memory map. |
| `AgentExecutionResult.java` | Success/output/error wrapper with `ok(...)` and `fail(...)` factories. |
| `ConversationMemoryStore.java` | Interface for loading, saving, and clearing workflow memory. |
| `ResearchAgent.java` | Agent contract: expose `type()` and execute a context. |

### `agent/application`

| File | Contents |
|---|---|
| `AgentRegistry.java` | Spring discovers all `ResearchAgent` beans and indexes them by `AgentType`. |
| `AgentPlanFactory.java` | Maps the four workflow-type strings to ordered agent plans, retries, and timeouts. |
| `AgentWorkflowEngine.java` | Main orchestration engine; builds context, executes/retries agents, persists execution records and outputs, updates statuses, publishes progress, and handles audio/chat special cases. |
| `InMemoryConversationMemoryStore.java` | Concurrent map keyed by workflow ID; temporary process-local memory, cleared at workflow end. |
| `WorkflowDispatchWorker.java` | Scheduled DB poller; concurrency semaphore; atomic `PENDING -> RUNNING` claim; submits engine work. |

### `agent/infrastructure/impl`

| File | Contents |
|---|---|
| `AbstractTemplateAgent.java` | Base implementation that assembles generic context and delegates structured generation to `AiTextService`. |
| `AnswerGeneratorAgent.java` | Generic `ANSWER_GENERATOR` agent for chat answers. |
| `CitationAgent.java` | Generic `CITATION` agent; current engine does not persist its output to citation rows. |
| `ContentCleaningAgent.java` | Cleans source whitespace/null characters and preserves source objects. |
| `CoordinatorAgent.java` | Generic final-stage coordinator component. |
| `EmbeddingAgent.java` | Splits source text into chunks, saves PostgreSQL chunks, and replaces Qdrant notebook vectors. |
| `FaqAgent.java` | Generic FAQ generation component; prompt/output shape is selected in `AiTextService`. |
| `MindmapAgent.java` | Generic mindmap generation component; prompt/output shape is selected in `AiTextService`. |
| `PodcastAgent.java` | Builds research transcript input from indexed chunks/source text and generates a speaker transcript. |
| `ResearchAnalystAgent.java` | Concatenates sources and requests evidence-based structured analysis. |
| `ResearchPlannerAgent.java` | Creates deterministic topic-based search queries. |
| `RetrieverAgent.java` | Performs notebook-scoped semantic/lexical retrieval for chat and returns passages. |
| `SummaryAgent.java` | Generic summary generation component. |
| `WebScrapingAgent.java` | Fetches URL sources, blocks private hosts, limits redirects/size, and strips basic HTML. |
| `WebSearchAgent.java` | Searches Brave, SerpAPI, or DuckDuckGo and normalizes/deduplicates links. |

### `ai/application`

| File | Contents |
|---|---|
| `AiTextService.java` | OpenRouter and Gemini HTTP clients, prompt construction, JSON normalization, provider fallback, and local extractive fallback. |
| `TextEmbeddingService.java` | OpenAI-compatible embedding client plus deterministic local hashing-vector fallback. |

### `auth`

| File | Contents |
|---|---|
| `auth/api/AuthController.java` | Authentication REST routes. |
| `auth/api/AuthDtos.java` | Java records for register, login, refresh, and auth responses. |
| `auth/application/AuthService.java` | Registration, login, refresh, logout, current-user lookup, password hashing, and token issuance. |
| `auth/domain/Role.java` | `USER` and `ADMIN` enum. |
| `auth/infrastructure/persistence/UserEntity.java` | JPA mapping for `users`; lifecycle timestamps and optimistic version. |
| `auth/infrastructure/persistence/UserRepository.java` | User lookup/exists queries and idempotent system-user insert. |
| `auth/infrastructure/persistence/RefreshTokenEntity.java` | JPA mapping for hashed refresh-token records. |
| `auth/infrastructure/persistence/RefreshTokenRepository.java` | Token lookup and atomic active-token revocation query. |

### `integration`

| File | Contents |
|---|---|
| `audio/AudioGenerationService.java` | Converts transcript to LemonFox or local espeak-ng audio bytes and uploads them. |
| `storage/MinioObjectStorageService.java` | MinIO/S3-compatible client, lazy bucket setup, audio upload, public URL construction. |
| `redis/CacheConfig.java` | Enables Spring caching and configures Redis JSON serialization and notebook TTL. |
| `kafka/OutboxPublisherWorker.java` | Scheduled publisher that leases ready outbox rows, sends them to Kafka, and records retry/published state. |
| `kafka/WorkflowKafkaConsumer.java` | Consumes workflow events and forwards them to the WebSocket publisher. |
| `client/ClientDatabaseConfig.java` | Conditionally creates a second `JdbcTemplate` when client synchronization is enabled. |
| `client/ClientNotebookStatusSync.java` | Mirrors notebook processing status into the client/BFF database. |
| `client/ClientNotebookOutputSync.java` | Mirrors summary, mindmap, FAQ, and audio output into client tables. |
| `client/ClientNotebookStatusReconciliationWorker.java` | Periodically repairs client status rows from Java's authoritative notebook state. |

### `research/api`

| File | Contents |
|---|---|
| `ProjectController.java` | Owner-scoped project CRUD/list endpoints. |
| `NotebookController.java` | Notebook CRUD/source-update/retry/mindmap/audio endpoints. |
| `ChatController.java` | Authenticated chat read and asynchronous message-send routes. |
| `WorkflowController.java` | Owner-scoped workflow history/latest routes. |
| `ResearchInternalController.java` | Internal API-key-compatible research/task/mindmap/audio routes. |
| `ChatInternalController.java` | Internal API-key-compatible synchronous chat route. |

### `research/application/dto`

| File | Contents |
|---|---|
| `ProjectDtos.java` | Project commands and `ProjectView` response record. |
| `NotebookDtos.java` | Source input/view, notebook command/view, FAQ and output records. |
| `ChatDtos.java` | Chat commands, internal history input, message view, and chat view. |
| `WorkflowDtos.java` | Workflow start command and workflow view. |
| `ResearchTaskDtos.java` | Compatibility task response/status/source records with snake_case JSON annotations. |

### `research/application/mapper`

| File | Contents |
|---|---|
| `ResearchMapper.java` | Converts JPA entities into API DTO records and combines output/FAQ rows. |

### `research/application/service`

| File | Contents |
|---|---|
| `ProjectApplicationService.java` | Project creation, owner-scoped listing/get, and cascading soft deletion of active notebooks. |
| `NotebookApplicationService.java` | Notebook/source/chat creation, validation, caching, cursor listing, source replacement, retry, soft delete, and derived workflow starts. |
| `ChatApplicationService.java` | Chat reads, async user-message workflow creation, synchronous internal chat, retrieval context, history, and assistant-message persistence. |
| `WorkflowApplicationService.java` | Creates workflow/outbox rows, owner checks, lifecycle transitions, and atomic claim delegation. |
| `ResearchInternalService.java` | Compatibility path with fixed system IDs, idempotent notebook/source creation, task status/result mapping, and derived workflow starts. |
| `ResearchRetrieverService.java` | Qdrant-first retrieval with PostgreSQL lexical fallback and all-chunk loading. |
| `QdrantVectorStoreService.java` | Custom Qdrant REST client for collection creation, upsert, filtered search, scroll, and notebook deletion. |
| `WorkflowTypes.java` | Constants for `NOTEBOOK_RESEARCH`, `CHAT_ANSWER`, `GENERATE_MINDMAP`, and `GENERATE_AUDIO_OVERVIEW`. |

### `research/domain`

| File | Contents |
|---|---|
| `AgentExecutionStatus.java` | Agent lifecycle values including retry and timeout states. |
| `DocumentParseStatus.java` | File parsing lifecycle. |
| `MessageRole.java` | `USER`, `ASSISTANT`, `SYSTEM`, `TOOL`. |
| `NotebookStatus.java` | `IN_QUEUE`, `IN_PROGRESS`, `PROCESSED`, `ERROR`. |
| `SessionStatus.java` | Generic session lifecycle. |
| `SourceType.java` | `URL`, `MANUAL`, `UPLOAD`. |
| `StorageProvider.java` | `MINIO`, `R2`, `S3`, `LOCAL`. |
| `Visibility.java` | `PRIVATE`, `TEAM`, `PUBLIC`. |
| `WorkflowStatus.java` | `PENDING`, `RUNNING`, `COMPLETED`, `FAILED`, `CANCELLED`. |

### `research/infrastructure/persistence/entity`

| File | Contents |
|---|---|
| `ProjectEntity.java` | `projects` mapping: owner/name/description/visibility. |
| `ResearchNotebookEntity.java` | `research_notebooks` mapping: project/owner/title/topic/status/message. |
| `ResearchSourceEntity.java` | `research_sources` mapping: type/URL/label/content/JSON metadata. |
| `ResearchDocumentEntity.java` | Document/file storage and parse-state mapping. |
| `ResearchChunkEntity.java` | Chunk text/index/token/metadata mapping. |
| `EmbeddingEntity.java` | Embedding provider/model/vector identity mapping. |
| `ChatEntity.java` | One chat per notebook. |
| `MessageEntity.java` | Chat message role/content/sequence/metadata. |
| `ResearchSessionEntity.java` | Generic notebook session state and metadata. |
| `WorkflowExecutionEntity.java` | Workflow lifecycle and metadata. |
| `AgentExecutionEntity.java` | Individual agent attempt and payloads. |
| `OutboxEventEntity.java` | Event payload and publish lease/retry state. |
| `NotebookOutputEntity.java` | Current summary/mindmap/audio URL aggregate. |
| `FaqEntity.java` | FAQ rows and ordering position. |
| `MindmapEntity.java` | Mindmap payload/version/status. |
| `AudioOverviewEntity.java` | Transcript/audio URL/storage/status. |
| `CitationEntity.java` | Citation references to message/chunk/source. |
| `TagEntity.java` | Tag name and color. |
| `NotebookTagEntity.java` | Join-row entity for notebook/tag association. |
| `NotebookTagId.java` | Embedded composite key of notebook UUID + tag UUID. |
| `ApiKeyEntity.java` | Per-user provider key metadata and encrypted secret. |
| `SettingEntity.java` | Per-user JSON setting by key. |

### `research/infrastructure/persistence/repository`

All repositories extend Spring Data `JpaRepository`, so basic CRUD is generated from the interface. Method names generate queries; explicit JPQL/native queries are used where locking, atomic claiming, or idempotent bootstrap is required.

| File | Important queries/role |
|---|---|
| `ProjectRepository.java` | Owner-scoped list/page/get and native idempotent system-project insert. |
| `ResearchNotebookRepository.java` | Owner/project/status queries, top-100 reconciliation query, and cursor query ordered by updated time/id. |
| `ResearchSourceRepository.java` | Active notebook sources and source-type filtering. |
| `ResearchDocumentRepository.java` | Active notebook documents and parse-status queries. |
| `ResearchChunkRepository.java` | Active notebook chunks and document-ordered chunks. |
| `EmbeddingRepository.java` | Vector ID lookup, notebook lookup, delete-by-notebook. |
| `ChatRepository.java` | One chat lookup and pessimistic-write lookup for sequence-safe writes. |
| `MessageRepository.java` | Ordered messages and active message count. |
| `ResearchSessionRepository.java` | Notebook/status session queries. |
| `WorkflowExecutionRepository.java` | Workflow list/latest/pending queries and atomic `claimPending`. |
| `AgentExecutionRepository.java` | Workflow history/status queries. |
| `OutboxEventRepository.java` | Ready-event selection and lease-based `claimForPublish`. |
| `NotebookOutputRepository.java` | One active output per notebook. |
| `FaqRepository.java` | Active FAQs ordered by position and creation time. |
| `MindmapRepository.java` | Active mindmap versions ordered newest first. |
| `AudioOverviewRepository.java` | Active audio versions ordered newest first. |
| `CitationRepository.java` | Notebook/message citation queries. |
| `TagRepository.java` | Active tag lookup by name. |
| `NotebookTagRepository.java` | Join rows by notebook or tag. |
| `ApiKeyRepository.java` | User/provider API-key queries. |
| `SettingRepository.java` | User settings and key lookup. |

### `shared`

| File | Contents |
|---|---|
| `api/CompatibilityHealthController.java` | `/api/health` JSON health response. |
| `api/CursorCodec.java` | Base64 URL-safe cursor encode/decode using timestamp + UUID. |
| `api/PageResponse.java` | Generic offset-page response record. |
| `api/CursorPageResponse.java` | Generic cursor-page response record. |
| `config/SecurityConfig.java` | Stateless security chain, permit rules, JWT/rate-limit filter order, method security, BCrypt bean. |
| `config/SecurityProperties.java` | Binds `security.jwt`, `security.refresh`, and `security.rate-limit`. |
| `config/async/AsyncConfig.java` | Creates a virtual-thread-per-task `ExecutorService`. |
| `config/websocket/WebSocketConfig.java` | STOMP broker, `/app` prefix, `/topic`/`/queue` broker, `/ws` endpoint, allowed origins. |
| `config/websocket/WebSocketAuthInterceptor.java` | JWT auth on STOMP CONNECT and resource ownership checks on SUBSCRIBE. |
| `exception/BadRequestException.java` | Domain exception for invalid business input. |
| `exception/ForbiddenException.java` | Domain exception for forbidden operations. |
| `exception/NotFoundException.java` | Domain exception for missing resources. |
| `exception/UnauthorizedException.java` | Domain exception for invalid credentials/internal API key. |
| `exception/GlobalExceptionHandler.java` | Converts validation, auth, not-found, conflict, malformed, and generic exceptions to JSON responses. |
| `persistence/AuditableSoftDeleteEntity.java` | Shared ID, audit columns, soft-delete timestamp, and optimistic version mapping. |
| `realtime/WorkflowProgressEvent.java` | Immutable event DTO. |
| `realtime/WorkflowRealtimePublisher.java` | Publishes progress to Kafka and forwards consumed events to WebSocket destinations. |
| `security/JwtService.java` | Signs/parses HMAC JWTs with role/email claims. |
| `security/JwtAuthenticationFilter.java` | Reads bearer token and populates Spring Security context. |
| `security/RefreshTokenService.java` | Generates, hashes, validates, atomically consumes, and revokes refresh tokens. |
| `security/RateLimitingFilter.java` | Redis minute-bucket limiter keyed by user principal or IP; fails open on Redis outage. |
| `security/InternalApiKeyGuard.java` | Constant-time internal BFF API-key validation. |
| `security/support/CurrentUser.java` | Converts the Spring principal to a UUID. |

### Java-module build, resource, deployment, and test files

| File | Contents |
|---|---|
| `backend-java/build.gradle.kts` | Gradle Kotlin DSL build: Java 21 toolchain, Spring Boot plugin, web/JPA/security/cache/Redis/WebSocket/Kafka/Actuator/Flyway/OpenAPI/AI/MinIO/JJWT dependencies, test configuration, and compiler release. |
| `backend-java/settings.gradle.kts` | Root project name and Foojay toolchain resolver plugin. |
| `backend-java/gradle.properties` | Gradle memory, encoding, parallel/caching flags, toolchain auto-download, and Java version property. |
| `backend-java/README.md` | Java-backend quick start, API docs URLs, test commands, Docker Compose and Kubernetes instructions. |
| `backend-java/src/main/resources/application.yml` | Base server, datasource, JPA, Flyway, Redis, Kafka, Qdrant, multipart, Actuator, OpenAPI, app integrations, cache, TTS, and security configuration with environment defaults. |
| `backend-java/src/main/resources/application-dev.yml` | Development logging overrides; enables DEBUG logging for `com.researchlm`. |
| `backend-java/src/main/resources/application-prod.yml` | Production graceful shutdown, health probes, and production logging levels. |
| `backend-java/src/main/resources/logback-spring.xml` | JSON console logging through Logstash encoder with application name as a custom field. |
| `backend-java/src/main/resources/db/migration/V1__init_schema.sql` | Initial PostgreSQL schema: users, projects, notebooks, sources, documents, chunks, embeddings, chats, messages, outputs/derived tables, workflows, outbox, and indexes. |
| `backend-java/src/main/resources/db/migration/V2__notebook_outputs.sql` | Adds the one-row-per-notebook `notebook_outputs` aggregate and active-row index. |
| `backend-java/docker/docker-compose.yml` | Local infrastructure topology and environment wiring for backend, PostgreSQL, Redis, Kafka/Zookeeper, Qdrant, MinIO, Prometheus, and optional Grafana. |
| `backend-java/docker/Dockerfile` | Multi-stage Java 21 image build; installs espeak-ng; runs the jar as non-root. |
| `backend-java/docker/init/01-create-client-db.sql` | Creates the optional client/BFF database used by migration synchronization. |
| `backend-java/docker/prometheus.yml` | Prometheus scrape configuration for backend metrics. |
| `backend-java/deploy/k8s/namespace.yaml` | Declares the `researchlm` Kubernetes namespace. |
| `backend-java/deploy/k8s/configmap.yaml` | Non-secret production environment values and service URLs. |
| `backend-java/deploy/k8s/secret.example.yaml` | Non-production template showing where real API/database/JWT secrets belong. |
| `backend-java/deploy/k8s/deployment.yaml` | Two-replica backend Deployment, env imports, resource limits, probes, and container security context. |
| `backend-java/deploy/k8s/service.yaml` | ClusterIP service mapping port 80 to container port 8081. |
| `backend-java/deploy/k8s/ingress.yaml` | NGINX ingress for `api.researchlm.local`, including long proxy timeouts useful for WebSockets. |
| `backend-java/deploy/k8s/hpa.yaml` | CPU-based HorizontalPodAutoscaler from 2 to 10 replicas. |
| `backend-java/deploy/k8s/kustomization.yaml` | Kustomize resource list for the namespace, config, secret template, deployment, service, ingress, and HPA. |
| `backend-java/src/test/java/com/researchlm/auth/application/AuthServiceTest.java` | Mockito unit test for duplicate-email registration rejection. |
| `backend-java/src/test/java/com/researchlm/shared/security/JwtServiceTest.java` | JWT generation and claim parsing test. |
| `backend-java/src/test/java/com/researchlm/shared/api/CursorCodecTest.java` | Cursor round-trip and blank-input tests. |
| `backend-java/src/test/java/com/researchlm/integration/RepositoryIntegrationTest.java` | Optional PostgreSQL Testcontainers persistence test gated by `RUN_TC_TESTS=true`. |

## 18. Configuration and environment variables

`src/main/resources/application.yml` contains defaults and environment substitutions. `application-dev.yml` enables more verbose `com.researchlm` logging. `application-prod.yml` enables graceful shutdown, probes, and production-level logging.

Important settings:

| Variable | Default/meaning |
|---|---|
| `APP_PORT` | `8081` |
| `SPRING_PROFILES_ACTIVE` | `dev` |
| `DATABASE_URL`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Main PostgreSQL connection |
| `JWT_SECRET` | Required Base64 secret of at least 256 bits |
| `JWT_ACCESS_TOKEN_MINUTES` | `30` |
| `JWT_REFRESH_TOKEN_DAYS` | `14` |
| `BACKEND_API_KEY` | Required for compatibility routes |
| `APP_ALLOWED_ORIGINS` | `http://localhost:3000` |
| `REDIS_HOST`, `REDIS_PORT` | Redis cache/rate-limit connection |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` locally |
| `KAFKA_TOPIC_WORKFLOW_EVENTS` | `workflow.events` |
| `QDRANT_ENABLED`, `QDRANT_URL`, `QDRANT_COLLECTION` | Vector search controls |
| `OPENAI_API_KEY`, `OPENAI_EMBEDDING_MODEL`, `OPENAI_EMBEDDING_DIMENSIONS` | Embeddings |
| `OPENROUTER_API_KEY`, `OPENROUTER_MODEL`, `OPENROUTER_BASE_URL` | Primary text model |
| `GEMINI_API_KEY`, `GEMINI_MODEL`, `GEMINI_BASE_URL` | Text-model fallback |
| `BRAVE_SEARCH_API_KEY`, `SERPAPI_API_KEY` | Search-provider options |
| `MINIO_ENDPOINT`, `MINIO_PUBLIC_URL`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_BUCKET` | Object storage |
| `TTS_PROVIDER`, `LEMONFOX_API_KEY`, `TTS_LOCAL_COMMAND` | Audio synthesis |
| `CLIENT_STATUS_SYNC_ENABLED`, `CLIENT_DATABASE_*` | Optional migration mirror |
| `NOTEBOOK_CACHE_TTL_MINUTES` | Notebook cache lifetime, default 10 minutes |
| `RATE_LIMIT_REQUESTS_PER_MINUTE` | Default 120 |

One detail to remember: the main datasource is configured under `spring.datasource`, while the optional client database is created manually with a second `JdbcTemplate` only when `app.client-sync.enabled=true`.

## 19. Local and production deployment

### Docker Compose

`backend-java/docker/docker-compose.yml` starts:

- the Java backend;
- PostgreSQL 16;
- Redis 7;
- Zookeeper and Kafka;
- Qdrant;
- MinIO;
- Prometheus;
- optional Grafana under the `full` profile.

The backend container uses internal service names such as `postgres`, `redis`, `kafka:29092`, `qdrant`, and `minio`. The local browser uses `MINIO_PUBLIC_URL=http://localhost:9000` while the backend reaches MinIO at `http://minio:9000`.

`docker/Dockerfile` uses a Gradle JDK 21 build stage, produces the Spring Boot jar, installs `espeak-ng` for local TTS, runs as a non-root Gradle user, exposes port 8081, and sets the UTC timezone.

`docker/init/01-create-client-db.sql` creates the separate client database used when migration synchronization is enabled. `docker/prometheus.yml` configures Prometheus scraping.

### Kubernetes

The manifests deploy two initial backend replicas, expose them through a ClusterIP service, and use an Ingress. The Deployment imports a ConfigMap and Secret, sets readiness/liveness probes, resource limits, non-root/security controls, and read-only root filesystem. The HPA scales from 2 to 10 replicas at 70% average CPU. The Kustomization and namespace files group the deployment.

`secret.example.yaml` is a template only; real secrets must not be committed.

## 20. Testing strategy

`build.gradle.kts` configures JUnit Platform and a Mockito Java agent. Tests run with one fork, a 256 MB heap, and SerialGC to keep CI/resource usage predictable.

| Test | What it verifies |
|---|---|
| `AuthServiceTest.java` | Registration rejects an already-used email. Uses Mockito. |
| `JwtServiceTest.java` | Access token can be generated and parsed; subject/email/role claims are correct. |
| `CursorCodecTest.java` | Cursor encode/decode and blank-cursor behavior. |
| `RepositoryIntegrationTest.java` | JPA/Flyway persistence of a user/project in PostgreSQL Testcontainers. Runs only when `RUN_TC_TESTS=true` and Docker is available. |

Commands from `backend-java/README.md`:

```text
gradle clean test
RUN_TC_TESTS=true gradle test
gradle bootRun
```

## 21. Reliability and safety details interviewers may ask about

### Idempotency and duplicate work

- Internal research reuses a notebook by the caller-provided UUID and deduplicates sources.
- Workflow claim is conditional on `status=PENDING`, so only one process wins.
- Outbox publication uses a `PUBLISHING` lease and retry timestamp.
- Refresh token consumption uses an atomic update.
- Derived outputs soft-delete previous active versions before replacement.

### Timeouts and retries

Every agent step has a configured timeout and usually two attempts. `CompletableFuture.orTimeout` prevents the engine from waiting indefinitely. Attempts are recorded in `agent_executions` with `RETRYING` or `TIMED_OUT` states.

### Transaction boundaries

Application service writes use `@Transactional`. Reads use `@Transactional(readOnly=true)`. JPA open-in-view is disabled, which prevents lazy-loading from leaking into the web layer and encourages explicit service-layer data loading.

### Soft deletion and optimistic locking

Rows are normally marked with `deletedAt` instead of physically deleted. `@Version` protects shared mutable entities from lost updates.

### SSRF and payload limits

Request annotations cap many strings and request sizes. URL sources must be HTTP(S). The scraping agent blocks private network addresses and limits redirects, response content types, response size, and normalized content length.

### Rate limiting

The Redis counter uses a key of the form `rate_limit:user:<principal>:<minute>` or `rate_limit:ip:<remote-address>:<minute>`. The default is 120 requests per minute. If Redis is down, the filter logs a warning and allows the request; authentication and validation still apply.

### Failure isolation

Search failure can degrade to supplied sources. Embedding provider failure can degrade to local vectors. Qdrant failure can degrade to PostgreSQL lexical search. OpenRouter can degrade to Gemini or local deterministic output. Progress-delivery failure does not fail the research workflow.

## 22. Design patterns used

- **Layered/hexagonal-style packaging:** API adapters, application services, domain types, and infrastructure persistence/integrations are separated.
- **Dependency injection:** Spring constructs dependencies through constructors; classes depend on interfaces where useful, such as `ResearchAgent` and `ConversationMemoryStore`.
- **Strategy/registry:** `AgentRegistry` selects an agent by `AgentType`; `AgentPlanFactory` selects a workflow strategy by type.
- **Template Method:** `AbstractTemplateAgent` supplies common structured-generation behavior; specialized agents override only when they need custom logic.
- **Repository pattern:** Spring Data repositories abstract persistence queries.
- **Outbox pattern:** workflow-created events are written to PostgreSQL before a scheduled publisher sends them to Kafka.
- **Fallback chain:** AI, search, embeddings, retrieval, and TTS each have degraded providers/paths.
- **DTO/mapper pattern:** entities do not get returned directly; `ResearchMapper` creates API response records.
- **Soft delete + audit:** shared persistence base class standardizes lifecycle metadata.

## 23. Likely interview questions and strong answers

### Why is workflow processing asynchronous?

Research includes network calls, model calls, scraping, vectorization, and TTS. Those operations can take seconds or minutes. The API stores a durable `PENDING` workflow and returns quickly; a worker processes it later and progress is delivered separately.

### Why store the workflow in PostgreSQL instead of using only Kafka?

PostgreSQL is already the system of record and gives the service queryable lifecycle state, atomic claiming, retries, task-status APIs, and recovery visibility. Kafka is used for event fan-out/progress in this implementation.

### How do you prevent two backend replicas from executing the same workflow?

The dispatcher may observe the same pending row in multiple replicas, but `WorkflowExecutionRepository.claimPending` updates only rows that are still `PENDING`. The returned update count must be 1 for the caller to submit the job, so only one replica wins.

### How does the agent pipeline pass data from one agent to another?

The previous result becomes the next `context.input()`. The engine also stores every output in a map keyed by agent name and preserves the original notebook JSON as `NOTEBOOK_CONTEXT`, so later agents can use both the latest result and the complete source context.

### What happens if the model returns Markdown instead of JSON?

`AiTextService.normalizeContent` removes JSON code fences and tries to parse the text. If parsing still fails, it wraps the text in an agent-specific shape such as `summary`, `answer`, or `result`.

### How does chat avoid sending the whole notebook to the model?

Research is chunked and indexed. The retriever uses Qdrant top-K semantic search filtered by notebook ID; if needed it uses lexical PostgreSQL chunks or raw sources. Only the retrieved context plus a bounded history/summary is sent to the answer generator.

### Why is the notebook ID part of the Qdrant filter?

It enforces tenant/notebook isolation at retrieval time. A semantically similar chunk from another notebook must not be returned for this question.

### What is the difference between an entity and a DTO?

An entity is a persistence mapping managed by JPA and contains database-oriented fields/lifecycle state. A DTO/record is the API contract. The mapper converts between them, preventing persistence structure from becoming the public API.

### Why use records?

Request/response DTOs and small domain values are immutable data carriers. Java records reduce boilerplate and make the API shapes explicit.

### Why is `ddl-auto` set to `validate`?

Flyway owns schema evolution. Hibernate only checks that mappings match the migrated schema, avoiding accidental production table creation or destructive schema changes.

### How are refresh tokens secured?

The raw token is random and returned once. Only its SHA-256 hash is stored. Refresh rotates by atomically revoking the active row, so replay and concurrent double-refresh are rejected.

### What happens when Redis is unavailable?

Notebook cache operations may fail according to the cache infrastructure, but the rate limiter explicitly fails open and lets security/input validation continue. Redis is treated as an availability optimization for rate limiting, not the authorization source.

### How is WebSocket authorization enforced?

The STOMP interceptor validates the JWT at CONNECT. On SUBSCRIBE it parses the notebook/workflow UUID and verifies owner access through repositories before allowing the subscription.

### How would you improve the current scaffold?

Good evidence-based improvements include persisting citation-agent output through `CitationRepository`, replacing process-local workflow memory with durable step state for crash recovery, using a dedicated queue/consumer model for high-volume jobs, adding more controller/service/agent contract tests, using signed URLs for production audio, and adding a real document parsing pipeline for `research_documents`.

## 24. Honest implementation-status notes

These points distinguish the current code from a fully finished enterprise system:

- `InMemoryConversationMemoryStore` is process-local and is cleared at the end of every workflow. A pod crash loses intermediate memory, although durable workflow/agent records remain.
- The scheduled DB dispatcher, not Kafka, runs workflows.
- `CitationAgent` exists, but the current engine does not persist generated citations through `CitationRepository`.
- Document, session, tags, settings, and per-user API-key entities/repositories exist in the schema/model, but there are no corresponding public controllers in this Java slice.
- Qdrant uses a custom REST client; the Spring AI Qdrant auto-configuration is explicitly excluded.
- Local hashing embeddings enable development but are not equivalent to a production embedding model.
- MinIO is configured with a public-read policy for local playback; production should use signed/CDN URLs.
- The compatibility service uses fixed system UUIDs and an optional second database connection to support staged migration from the existing client/BFF.

## 25. The best way to explain the project aloud

Use this order in an interview:

1. Start with the product: “It turns research inputs into a notebook with searchable sources and generated outputs.”
2. State the Java boundary: “This is a Spring Boot 3.5, Java 21 service on port 8081.”
3. Explain the synchronous boundary: “Controllers validate and persist quickly; long-running work is represented by a workflow row.”
4. Explain dispatch: “A scheduled worker atomically claims pending workflows and submits them to virtual-thread execution.”
5. Explain the engine: “A plan factory selects ordered agents, the registry resolves implementations, and the engine passes JSON input plus notebook memory.”
6. Explain retrieval: “Sources are chunked, embedded, stored in PostgreSQL/Qdrant, and retrieved notebook-scoped for chat.”
7. Explain outputs: “The engine persists summary, FAQs, mindmap, audio transcript/URL, and chat messages.”
8. Explain operations: “JWT security, refresh rotation, Redis rate limiting/cache, Kafka progress events, STOMP WebSockets, Actuator metrics, Docker, and Kubernetes.”
9. Finish with tradeoffs: “The current Java migration keeps compatibility routes and fallbacks, but workflow memory and some domain tables are still scaffold-level.”

That gives the interviewer the business purpose, runtime flow, code organization, data model, integrations, security, reliability, and current limitations in a coherent sequence.
