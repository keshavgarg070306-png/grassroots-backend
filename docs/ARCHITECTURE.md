# System Architecture: Grassroots Radar (v2)

This document provides a high-level architectural overview of Grassroots Radar. It outlines module structure, component boundaries, data flow, and database models.

---

## 1. System Topology & Repository Layout

```mermaid
graph TD
    ClientWeb["Web Client (React 19 + Vite + Tailwind v4)<br/>c:/.../grassroots-frontend"]
    API["Spring Boot Backend (Java 22, v3.2.5)<br/>c:/.../grassroots-radar"]
    Postgres[(PostgreSQL / H2 In-Memory DB)]
    Redis[(Redis Cache / Session Store)]
    Cloudinary[Cloudinary CDN / Video Storage]
    OpenAI[Spring AI / OpenAI Services]

    ClientWeb -->|REST / HTTPS| API
    ClientWeb -->|STOMP over WebSocket /ws| API
    API -->|JPA / JDBC| Postgres
    API -->|Jedis / Lettuce Cache| Redis
    API -->|Direct SDK Upload| Cloudinary
    API -->|LLM & Embeddings| OpenAI
```

> [!NOTE]
> **Repository Separation**: The codebase is organized as two sister repositories under `c:\Users\asus\OneDrive\Desktop\whycoding\`:
> - `grassroots-radar` (`keshavgarg070306-png/grassroots-backend`): Spring Boot 3.2.5 backend application.
> - `grassroots-frontend` (`keshavgarg070306-png/grassroots-frontend`): React 19, Vite, Tailwind CSS frontend application.

---

## 2. Backend Architecture (`grassroots-radar`)

### Core Packages (`com.grassroots`)
- **`config/`**: System configuration (Security, CORS, Redis caching, WebSockets STOMP broker, Cloudinary integration, Correlation ID logging).
- **`security/`**: JWT authentication filter (`JwtFilter`), token generator/validator (`JwtUtil`), custom user details provider (`CustomUserDetailsService`), password encryption (`BCryptPasswordEncoder`), RBAC security filter chain.
- **`controller/`**: REST API endpoints for authentication, athlete profile management, scout search & discovery, shortlisting, reels/interactions, notifications, video upload, and AI copilot.
- **`service/`**: Domain business logic, transaction boundaries (`@Transactional`), caching decorators (`@Cacheable`, `@CacheEvict`), email OTP dispatching, PDF scout card generation.
- **`repository/`**: Spring Data JPA repositories handling persistence and query execution.
- **`entity/`**: Relational database entities mapping users, athletes, performance metrics, shortlists, reels, interactions, and notifications.
- **`dto/`**: Strict contract schemas separating external API representations from internal JPA entities.

### Data Flow Patterns
1. **Synchronous HTTP Flow**:
   `HTTP Request -> CorrelationIdFilter -> JwtFilter -> SecurityFilterChain -> Controller -> DTO Validation -> Service -> Repository -> PostgreSQL / H2 -> DTO -> HTTP Response`
2. **Real-Time Notification Flow**:
   `Business Event (e.g. Shortlist / Stage Change) -> NotificationService -> NotificationRepository (Persist DB) -> SimpMessagingTemplate -> /topic/notifications/{userId}`
3. **Caching Layer (Redis)**:
   - Cache keys for search queries and frequently accessed athlete profiles.
   - Cache eviction triggered on profile updates and shortlist mutations.

---

## 3. Database Schema Overview

```mermaid
erDiagram
    USERS ||--o| ATHLETES : "has profile (1:1)"
    USERS ||--o{ SHORTLISTS : "scout creates (1:N)"
    ATHLETES ||--o{ SHORTLISTS : "shortlisted in (1:N)"
    ATHLETES ||--o{ PERFORMANCE_METRICS : "tracks (1:N)"
    ATHLETES ||--o{ REELS : "uploads (1:N)"
    USERS ||--o{ INTERACTIONS : "likes/saves (1:N)"
    REELS ||--o{ INTERACTIONS : "receives (1:N)"
    USERS ||--o{ NOTIFICATIONS : "receives (1:N)"

    USERS {
        bigint id PK
        string name
        string email UK
        string password_hash
        enum role "ATHLETE, SCOUT, (ADMIN planned)"
        boolean email_verified
        string provider
        timestamp created_at
    }

    ATHLETES {
        bigint id PK
        bigint user_id FK,UK
        string sport
        enum age_group
        string city
        string state
        text bio
        string video_url
        string photo_url
        double latitude
        double longitude
        timestamp created_at
    }

    SHORTLISTS {
        bigint id PK
        bigint scout_id FK
        bigint athlete_id FK
        text note
        timestamp created_at
    }

    PERFORMANCE_METRICS {
        bigint id PK
        bigint athlete_id FK
        string metric_type
        double metric_value
        timestamp timestamp
    }

    NOTIFICATIONS {
        bigint id PK
        bigint user_id FK
        string title
        string message
        string type
        boolean is_read
        timestamp created_at
    }
```

---

## 4. Frontend Architecture (`grassroots-frontend`)

### Technology Foundations
- **React 19** with **Vite 8**
- **Tailwind CSS v4** (`@tailwindcss/vite` v4.3.3) with CSS-first `@theme` block architecture
- **Design Tokens**: Standardized CSS variables on `:root` and `.dark` with Electric Lime accent (`#C6FF3D`), deep tactical dark base (`#0A0B10`), accessible contrast ratios (WCAG AA/AAA compliant).
- **Headless UI Primitives**: Radix UI headless components (`@radix-ui/react-dialog`, `tabs`, `dropdown-menu`, `tooltip`, `avatar`, `label`, `slot`) with `clsx` + `tailwind-merge` (`cn()` helper).
- **Toast System**: `sonner` integrated with design tokens.
- **Routing**: `react-router-dom` v7 with role-based code-split lazy routes (`AthleteLayout`, `ScoutLayout`), plus dev-only `/design-system` visual catalog guarded by `import.meta.env.DEV`.
- **State Management**:
  - `AuthContext`: Token storage, user claims hydration (`token`, `role`, `id`, `name`), login/logout lifecycle.
  - `NotificationContext`: STOMP client subscription to `/topic/notifications/{userId}`, live unread badge, fallback REST log polling.
  - `ThemeContext`: Dark/light toggle syncing both `.dark` CSS class and `data-theme` attribute, with inline blocking head script to eliminate theme flash (FOUC).
- **Motion & Visualization**:
  - `framer-motion` v12 for GPU-accelerated page transitions, hover states, and drawer springs, respecting `prefers-reduced-motion`.
  - `apexcharts` / `react-apexcharts` for athletic percentile & telemetry radars.
  - `leaflet` / `react-leaflet` for tactical scouting map.

---

## 5. Planned v2 Pipeline & Governance Additions

To extend Grassroots Radar into a complete talent and recruitment pipeline:
1. **Trial Pipeline Subsystem**:
   - Entities: `TrialInvitation` (with status: `PENDING`, `ACCEPTED`, `DECLINED`, `RESCHEDULE_REQUESTED`), `PipelineStage` (Stages: `SPOTTED`, `INVITED`, `TRIAL_DONE`, `SHORTLISTED`, `OFFERED`), `TrialFeedback`.
2. **Governance Subsystem**:
   - Entities: `VerificationRequest` (Scout/Academy verification queue), `ReportDispute`, `AuditLog` (immutable ledger of critical actions).
3. **Structured Real-time Chat**:
   - Real-time chat channel and message cards built over WebSocket with structured card payloads (invitation, reschedule, feedback, contract offer).
