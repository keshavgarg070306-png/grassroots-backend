# Production Deployment, Operations & Observability Guide

This document outlines the deployment process, environment variable requirements, local orchestration, CI/CD pipeline automation, and on-call operational runbook for the **Grassroots Radar** platform.

---

## 1. Quick Start: One-Command Local Orchestration

The entire stack (PostgreSQL with PgVector, Redis, Spring Boot Backend, and React Frontend) is orchestrated via Docker Compose.

### Prerequisites
- Docker Engine 24+ & Docker Compose v2+
- `.env` file configured in the backend root directory (copy from `.env.example`)

### Running Locally
```bash
# 1. Clone repositories (side by side in same parent folder)
# grassroots-radar/
# grassroots-frontend/

# 2. Configure environment
cp .env.example .env

# 3. Spin up full stack
docker compose up --build
```

### Accessing Services
- **Frontend Web Application**: [http://localhost:3000](http://localhost:3000)
- **Backend REST & WebSocket API**: [http://localhost:8080](http://localhost:8080)
- **Actuator Health & Metrics**: [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health)
- **OpenAPI Swagger UI**: [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- **PostgreSQL (PgVector)**: `localhost:5432` (`grassroots_db`)
- **Redis Cache**: `localhost:6379`

---

## 2. Production Environment Variables Matrix

All configuration parameters in `application-prod.properties` and the frontend are driven via environment variables without hardcoded fallbacks:

| Variable | Category | Required | Description | Example / Default |
|---|---|---|---|---|
| `DB_URL` | Database | Yes (or Host/Port/Name) | JDBC connection string | `jdbc:postgresql://postgres.render.com:5432/grassroots_db` |
| `DB_HOST` | Database | Conditional | PostgreSQL Host | `postgres.render.com` |
| `DB_PORT` | Database | Conditional | PostgreSQL Port | `5432` |
| `DB_NAME` | Database | Conditional | PostgreSQL Database Name | `grassroots_prod` |
| `DB_USERNAME` | Database | Yes | Database User | `grassroots_user` |
| `DB_PASSWORD` | Database | Yes | Database Password | `[SECRET]` |
| `SPRING_PROFILES_ACTIVE` | Runtime | Yes | Active Spring profile | `prod` |
| `PORT` | Server | Yes | Web Server Port | `8080` (or injected by Render) |
| `JWT_SECRET` | Security | Yes | Base64-encoded 256-bit secret key | `[MIN_32_BYTES_BASE64]` |
| `JWT_EXPIRATION` | Security | No | JWT validity in milliseconds | `86400000` (24 hours) |
| `CLOUDINARY_URL` | Media | Yes | Cloudinary media upload URL | `cloudinary://api_key:api_secret@cloud_name` |
| `REDIS_HOST` | Caching | Yes | Redis host address | `redis.render.com` / `localhost` |
| `REDIS_PORT` | Caching | No | Redis port | `6379` |
| `REDIS_PASSWORD` | Caching | No | Redis auth password | `[OPTIONAL_SECRET]` |
| `OPENAI_API_KEY` | AI Copilot | Yes | OpenAI API Key for Chat/Embeddings | `sk-proj-...` |
| `OPENAI_CHAT_MODEL` | AI Copilot | No | Chat completion model | `gpt-4o-mini` |
| `OPENAI_EMBEDDING_MODEL`| AI Copilot | No | Text embedding model | `text-embedding-3-small` |
| `PGVECTOR_INIT_SCHEMA` | Vector DB | No | Initialize vector tables automatically | `true` |
| `COPILOT_RATE_LIMIT` | Rate Limit| No | Maximum copilot queries per minute | `15` |
| `COPILOT_TIMEOUT` | Reliability| No | Timeout in seconds for AI response | `30` |
| `VITE_API_BASE_URL` | Frontend | Yes | Base URL for frontend Axios calls | `https://api.grassrootsradar.com` |

---

## 3. CI/CD Pipelines & Branch Protection

### Automated GitHub Actions Workflows

1. **Backend CI (`.github/workflows/ci.yml`)**:
   - Triggers on every pull request and push to `main` and `develop`.
   - Spins up ephemeral PostgreSQL (with `pgvector:pg15`) and Redis containers.
   - Executes the complete test suite: `mvn clean test jacoco:report`.
   - Validates the evaluation dataset schema: `mvn test -Dtest=EvalQueriesSchemaTest`.
   - Builds production JAR artifact: `mvn package -DskipTests`.

2. **Frontend CI (`.github/workflows/ci.yml`)**:
   - Triggers on every pull request and push to `main` and `develop`.
   - Installs dependencies (`npm ci`).
   - Runs linter: `npm run lint`.
   - Executes production build: `npm run build`.

### Branch Protection Recommendations for `main`
In GitHub repository settings (`Settings -> Branches -> Add branch protection rule` for `main`):
- [x] **Require a pull request before merging**
- [x] **Require status checks to pass before merging**:
  - `Build, Test & Package` (Backend)
  - `Lint & Build Frontend` (Frontend)
- [x] **Require branches to be up to date before merging**
- [x] **Do not allow bypassing the above settings**

---

## 4. Observability & On-Call Runbook

### Health Check Endpoint
- **URL**: `GET /actuator/health`
- **Behavior**: Returns HTTP 200 `{"status": "UP"}` when database, Redis, and disk space are healthy.
- **Monitoring Integration**: Configure AWS Route53 / Render / Datadog synthetic monitors to probe `/actuator/health` every 30 seconds.

### Structured Logging & Correlation IDs
- Every HTTP request passing through the system is assigned a unique `X-Correlation-Id` via `CorrelationIdFilter`.
- If the incoming request has `X-Correlation-Id` or `X-Request-Id`, it is preserved; otherwise, a new UUID is generated.
- The ID is stored in SLF4J MDC and injected into every log line:
  ```text
  2026-08-22 12:45:00.123 [http-nio-8080-exec-1] INFO  com.grassroots.ai.CopilotService [corrId=4f2a1b-9c8e-...] - Copilot query completed in 412ms | Tools called: 2
  ```
- The `X-Correlation-Id` is returned in the HTTP response header for client-side tracing.

### AI Copilot Metrics & Tracing
The `CopilotObservabilityService` exports Micrometer metrics accessible at `/actuator/metrics`:
- `copilot.query.total.duration`: End-to-end request latency distribution.
- `copilot.llm.call.duration`: Latency of raw model inference.
- `copilot.tool.duration` (tagged by `tool`): Latency breakdown per individual tool call.
- `copilot.tokens.prompt` & `copilot.tokens.completion`: Token consumption volume.
- `copilot.query.success` & `copilot.query.error` (tagged by `type`): Reliability ratios.

### On-Call Incident Troubleshooting Runbook

#### Scenario A: High AI Copilot Latency or Timeouts
1. Inspect log lines for `[corrId=...]` with messages containing `Copilot query timed out after 30s`.
2. Check `copilot.tool.duration` metrics to determine whether latency is driven by LLM inference or slow SQL queries in `SearchService`.
3. Check Redis connectivity if rate-limiter locks occur.

#### Scenario B: Rate Limiting / 429 Errors
1. Verify `copilot.rate-limit.requests-per-minute` configuration.
2. Check Redis key `copilot_rate:{userId}` for request burst patterns.

#### Scenario C: Database or Vector Store Disconnection
1. Probe `/actuator/health` to pinpoint failing component (`db` or `redis`).
2. Verify PostgreSQL container has the `vector` extension loaded:
   ```sql
   SELECT * FROM pg_extension WHERE extname = 'vector';
   ```
