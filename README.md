# Grassroots Radar Backend — Production Architecture & API Reference

Grassroots Radar is a high-performance sports talent discovery, evaluation, and recruitment platform designed to help verified scouts discover, track, and trial promising grassroots athletes across multiple sports.

The backend is built with Spring Boot 3.2.5 and Java 22, providing hardened RESTful APIs, real-time WebSocket notifications, AI-powered scouting copilot capabilities, geospatial talent map search, media asset processing via Cloudinary, and enterprise-grade Google OAuth 2.0 authentication.

---

## 1. System Architecture & Layered Design

The application adheres to clean architecture principles and a strict unidirectional layered flow:

```
Controller  ──▶  Service  ──▶  Repository  ──▶  Database (PostgreSQL / H2)
    │               │
    ▼               ▼
DTO Layer      Domain Entities
```

- **Controller Layer (`com.grassroots.controller`)**: Exposes RESTful endpoints, handles HTTP parameter binding, input validation (`@Valid`), role-based authorization annotations (`@PreAuthorize`), and delegates business logic exclusively to services. Returns standard `ResponseEntity<T>` and centralized error envelopes (`ApiErrorResponse`).
- **Service Layer (`com.grassroots.service`)**: Encapsulates transactional business logic, coordinate boundary validations, security checks, and notification event publishing. Enforces strict `@Transactional` boundaries where multiple mutations must succeed or fail atomically.
- **Repository Layer (`com.grassroots.repository`)**: Spring Data JPA repositories featuring optimized JPQL index-backed queries, DTO projections (e.g. `MapPinResponse`), and join fetches to prevent N+1 query overhead.
- **Security & OAuth Layer (`com.grassroots.security`)**: Stateless JWT authentication with JJWT, Spring Security OAuth2 Client integration for Google login, role escalation prevention, and in-memory TTL-bounded authorization code exchange store.

---

## 2. Technology Stack

- **Runtime & Language**: Java 22 (LTS)
- **Framework**: Spring Boot 3.2.5
- **Security**: Spring Security 6, Spring OAuth2 Client, JJWT 0.12.5, BCrypt password hashing
- **Persistence**: Spring Data JPA, Hibernate 6, Flyway Database Migrations
- **Databases**:
  - PostgreSQL 16 with PgVector (Production)
  - H2 Database (Local development & automated test suites)
- **Caching & Broker**: Redis / Lettuce (Spring Cache, Rate limiting)
- **Real-Time Communication**: Spring WebSocket with STOMP & SockJS
- **Media Processing**: Cloudinary Java SDK with fallback local storage
- **PDF Generation**: OpenPDF 1.3.40
- **Build Tool**: Apache Maven 3.9+
- **Containerization**: Multi-stage Dockerfile with JVM container ergonomics
- **Deployment Platform**: Render (`render.yaml` Blueprint)

---

## 3. Google OAuth 2.0 Flow (Secure Exchange Pattern)

To avoid exposing sensitive JWT tokens in browser URL address bars, history, or HTTP referrer headers, the application implements a **Single-Use Backend Authorization Code Exchange Pattern**:

```
+----------+             +-----------------+             +--------------------+             +---------------+
| Frontend |             | Backend (Spring)|             | Google Auth Server |             | Exchange Store|
+----------+             +-----------------+             +--------------------+             +---------------+
     |                            |                               |                         |
     | 1. "Continue with Google"  |                               |                         |
     |--------------------------->|                               |                         |
     |   GET /oauth2/             |                               |                         |
     |   authorization/google     | 2. Redirect to Google Consent |                         |
     |                            |------------------------------>|                         |
     | 3. User authenticates & consents                           |                         |
     |<==========================================================>|                         |
     |                                                            |                         |
     | 4. Redirect with Auth Code                                 |                         |
     |    GET /login/oauth2/code/google?code=...                  |                         |
     |----------------------------------------------------------->|                         |
     |                            |                               |                         |
     |                            | 5. Validate code & fetch info |                         |
     |                            |------------------------------>|                         |
     |                            |<------------------------------|                         |
     |                            |    (verified email, name)     |                         |
     |                            |                               |                         |
     |                            | 6. Find/Create User (Role=ATHLETE)                      |
     |                            | 7. Generate JWT & one-time code                         |
     |                            | 8. Store (code -> JWT, 5m TTL)|                         |
     |                            |-------------------------------------------------------->|
     | 9. 302 Redirect to Frontend|                               |                         |
     |    FRONTEND_REDIRECT_URI?code={exchange_code}              |                         |
     |<---------------------------|                               |                         |
     |                                                            |                         |
     | 10. POST /api/auth/oauth2/exchange                         |                         |
     |     Body: { "code": "{exchange_code}" }                    |                         |
     |--------------------------->|                               |                         |
     |                            | 11. Consume code (single-use) |                         |
     |                            |-------------------------------------------------------->|
     |                            |<--------------------------------------------------------|
     |                            |                               |                         |
     | 12. 200 OK                 |                               |                         |
     |     { token, email, role } |                               |                         |
     |<---------------------------|                               |                         |
```

### Key Security Safeguards
1. **Verified Email Requirement**: Rejects any OAuth account if `email_verified` attribute is false.
2. **Privilege Escalation Protection**: Existing accounts retain their assigned roles upon Google login. New Google users are automatically assigned `Role.ATHLETE`. `Role.SCOUT` cannot be acquired through Google OAuth.
3. **Single-Use Code Store**: The exchange code is generated using cryptographically secure `UUID`, valid for exactly 5 minutes, and removed immediately upon first consumption.
4. **No Raw Secrets in URL**: URL parameters never carry JWTs or authentication credentials.

---

## 4. Environment Variables Configuration

| Variable | Description | Default / Example |
|---|---|---|
| `DB_URL` | JDBC URL for PostgreSQL | `jdbc:postgresql://localhost:5432/grassroots_db` |
| `DB_USERNAME` | PostgreSQL database username | `grassroots_user` |
| `DB_PASSWORD` | PostgreSQL database password | `grassroots_pass` |
| `JWT_SECRET` | 256-bit Base64-encoded secret for signing JWTs | *Base64 string* |
| `JWT_EXPIRATION` | JWT token lifetime in milliseconds | `86400000` (24h) |
| `SCOUT_REGISTRATION_SECRET` | Mandatory secret required to register as `ROLE_SCOUT` | *Random secure secret* |
| `CORS_ALLOWED_ORIGINS` | Comma-delimited list of permitted CORS web origins | `http://localhost:3000,http://localhost:5173` |
| `GOOGLE_CLIENT_ID` | Google Cloud Console OAuth 2.0 Client ID | `*.apps.googleusercontent.com` |
| `GOOGLE_CLIENT_SECRET` | Google Cloud Console OAuth 2.0 Client Secret | `GOCSPX-...` |
| `GOOGLE_REDIRECT_URI` | Backend OAuth callback pattern | `{baseUrl}/login/oauth2/code/{registrationId}` |
| `FRONTEND_OAUTH_REDIRECT_URI` | Frontend redirect destination receiving exchange code | `http://localhost:3000/oauth2/redirect` |
| `CLOUDINARY_URL` | Cloudinary storage URI | `cloudinary://key:secret@cloud_name` |
| `REDIS_HOST` | Redis hostname | `localhost` |
| `REDIS_PORT` | Redis port | `6379` |
| `PORT` | HTTP server port | `8080` |

---

## 5. Google Cloud Console Setup

1. Open the [Google Cloud Console](https://console.cloud.google.com/).
2. Create or select an existing Google Cloud project.
3. Navigate to **APIs & Services** > **OAuth consent screen**:
   - User Type: **External**.
   - Fill in App Name, User support email, and Developer contact information.
   - Add scopes: `.../auth/userinfo.email`, `.../auth/userinfo.profile`, `openid`.
4. Navigate to **APIs & Services** > **Credentials**:
   - Click **Create Credentials** > **OAuth client ID**.
   - Application type: **Web application**.
   - **Authorized JavaScript origins**:
     - Local: `http://localhost:3000`, `http://localhost:8080`
     - Production: `https://your-frontend-app.onrender.com`, `https://your-backend-api.onrender.com`
   - **Authorized redirect URIs**:
     - Local: `http://localhost:8080/login/oauth2/code/google`
     - Production: `https://your-backend-api.onrender.com/login/oauth2/code/google`
5. Copy the generated **Client ID** and **Client Secret** into your `.env` or Render environment settings.

---

## 6. How to Run Locally

### Option 1: In-Memory Development Mode (H2 + Mock Redis)
```bash
# 1. Clone repository and verify environment
cp .env.example .env

# 2. Run application via Maven wrapper
./mvnw clean spring-boot:run
```
- API Base URL: `http://localhost:8080`
- Swagger UI Documentation: `http://localhost:8080/swagger-ui.html`
- OpenAPI Specification: `http://localhost:8080/v3/api-docs`
- H2 Console: `http://localhost:8080/h2-console` (`jdbc:h2:mem:grassroots_db`, user: `sa`, password: *empty*)

### Option 2: Full Dockerized Stack (PostgreSQL + Redis + App)
```bash
# Build and run Postgres, Redis, and Backend
docker-compose up -d --build
```

---

## 7. Render Deployment Instructions

The repository includes a ready-to-deploy Render Blueprint specification (`render.yaml`).

1. Log into [Render.com](https://render.com).
2. Go to **Blueprints** and connect your GitHub repository: `https://github.com/keshavgarg070306-png/grassroots-backend`.
3. Render automatically provisions:
   - A managed **PostgreSQL Database** (`grassroots-db`) with persistent storage.
   - A web service (`grassroots-radar-backend`) running Docker.
4. Set the following required secrets in the Render Dashboard:
   - `JWT_SECRET`
   - `SCOUT_REGISTRATION_SECRET`
   - `GOOGLE_CLIENT_ID`
   - `GOOGLE_CLIENT_SECRET`
   - `CLOUDINARY_URL`
   - `CORS_ALLOWED_ORIGINS` (e.g. `https://your-frontend.onrender.com`)
   - `FRONTEND_OAUTH_REDIRECT_URI` (e.g. `https://your-frontend.onrender.com/oauth2/redirect`)
5. Health checks: Render monitors `/actuator/health` to confirm successful zero-downtime rollouts.

---

## 8. Frontend Integration Guide (React / Next.js)

### Initiating Google Login
Place an anchor or button directing users to the backend OAuth authorization entry point:
```tsx
const handleGoogleLogin = () => {
  window.location.href = `${API_BASE_URL}/oauth2/authorization/google`;
};
```

### Handling OAuth Callback & Code Exchange
Create a route component mounted at `/oauth2/redirect`:
```tsx
import React, { useEffect, useState } from 'react';
import { useSearchParams, useNavigate } from 'react-router-dom';

export const OAuth2RedirectHandler = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const code = searchParams.get('code');
    const err = searchParams.get('error');

    if (err) {
      setError(`Authentication failed: ${err}`);
      return;
    }

    if (code) {
      fetch(`${API_BASE_URL}/api/auth/oauth2/exchange`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ code }),
      })
        .then((res) => {
          if (!res.ok) throw new Error('Code exchange failed');
          return res.json();
        })
        .then((data) => {
          // data contains: { token, email, name, role }
          localStorage.setItem('token', data.token);
          localStorage.setItem('user', JSON.stringify(data));
          navigate('/dashboard');
        })
        .catch((e) => setError(e.message));
    }
  }, [searchParams, navigate]);

  if (error) return <div className="alert-error">{error}</div>;
  return <div>Completing Google sign-in...</div>;
};
```

---

## 9. API Reference Highlights

### Authentication & OAuth
- `POST /api/auth/register` — Register a new account (`scoutSecret` required for `ROLE_SCOUT`).
- `POST /api/auth/login` — Authenticate using email and password.
- `GET /oauth2/authorization/google` — Trigger Google OAuth 2.0 flow.
- `POST /api/auth/oauth2/exchange` — Exchange single-use authorization code for JWT `AuthResponse`.

### Athlete Profiles & Privacy
- `GET /api/athletes/{id}` — **Public Endpoint**. Retrieves profile without sensitive contact details (`email: null`).
- `GET /api/athletes/me` — **Authenticated Endpoint**. Returns full profile including verified email.
- `POST /api/athletes/profile` — Create or update own athlete profile.
- `GET /api/athletes/{id}/export` — Export PDF scouting report (sanitized against null values).

### Map & Search Performance
- `GET /api/search/athletes` — Paginated search with sport, state, and age group filters. Strict pagination validation (`page >= 0`, `1 <= size <= 100`).
- `GET /api/search/athletes/map?minLat=&maxLat=&minLng=&maxLng=` — Geospatial viewport DTO projection returning only necessary coordinates and pin metadata.

### Shortlisting & Atomic Actions
- `POST /api/shortlist` — Atomically saves shortlist entry and creates athlete notification (fail-together rollback).
- `GET /api/shortlist` — Lists authenticated scout's shortlisted athletes using fetch-joined queries.

### Reels & Concurrent Likes
- `POST /api/reels/{id}/like` — Toggle like with atomic database counter synchronization (`syncLikesCount`).
- `PUT /api/reels/{id}/like` — Idempotent like operation.
- `DELETE /api/reels/{id}/like` — Idempotent unlike operation.

### Notifications & IDOR Protection
- `GET /api/notifications` — List authenticated user's notifications.
- `PATCH /api/notifications/{id}/read` — Mark notification read; strictly enforces authenticated user ownership.

---

## 10. Verification & Test Suite Execution

To run the complete test suite including OAuth 2.0 flows, security policies, concurrency handling, and integration tests:

```bash
# Execute unit and integration tests (167 tests, 0 failures, 0 errors)
./mvnw clean test

# Package production executable archive
./mvnw package -DskipTests=false
```

JaCoCo code coverage reports are generated automatically at `target/site/jacoco/index.html`.
