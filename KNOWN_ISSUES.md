# Known Issues & Security Audit Findings (Deferred to Phase 1+)

The following security findings, architectural gaps, and deferred features were identified during the Phase 0 baseline audit. These are out of scope for the hygiene baseline and are deferred to Phase 1 or later:

## 1. Security & Configuration Gaps

### Direct Hibernate Schema Mutation in Production
- **Status**: Deferred
- **Finding**: `application-prod.properties` uses `spring.jpa.hibernate.ddl-auto=update`.
- **Risk**: Allowing Hibernate to directly modify a production database schema on startup can lead to data corruption, locks, or untracked state drift.
- **Remediation**: Transition to a schema migration library (e.g. Flyway or Liquibase) in Phase 1 to track all schema changes in git and execute them deterministically.

### Hardcoded Placeholder Fallbacks in Development Properties
- **Status**: Partial Remediation (Resolved in production)
- **Finding**: While production profile fallback secrets were removed, the default `application.properties` still contains default local fallback values for `jwt.secret` and `cloudinary.url`.
- **Risk**: Prevents failing fast during local development if configurations are missing, and developers might accidentally use default development keys.
- **Remediation**: Development profiles should log a warning or enforce environment configuration check.

### Authentication Rate Limiting
- **Status**: Deferred (Planned for Phase 1)
- **Finding**: The `/api/auth/login` and `/api/auth/register` endpoints do not implement rate limiting.
- **Risk**: Vulnerable to credential stuffing, brute force, and denial-of-service (DoS) attacks.
- **Remediation**: Introduce a rate-limiting filter (e.g., Spring Cloud Gateway, Bucket4j, or Redis-backed rate limiter in Phase 1).

---

## 2. Structural & Code Gaps

### Minimal Exception Handling
- **Status**: Remediated (Phase 0 base handler created)
- **Finding**: The codebase lacked a standard exception mapping mechanism, causing raw servlet exceptions to crash MockMvc and Tomcat error pages to leak stack traces.
- **Remediation**: A base `GlobalExceptionHandler` was added to catch `RuntimeException` and return clean JSON. This should be expanded to support RFC 7807 (Problem Details) and map specific constraint/validation exceptions.

---

## 3. Missing Infrastructure (Phase 1 Backlog)

The following components are claimed as requirements or dependencies elsewhere in documentation but are not yet implemented in the backend codebase:

### Redis Cache & Session Store
- **Description**: No Redis configuration, caching services, or session tracking classes exist in the current backend project.
- **Schedule**: To be implemented during Phase 1.

### WebSockets / Real-Time Notification Engine
- **Description**: No WebSocket endpoints, message brokers, or event-driven controllers are implemented. Notifications are currently persisted to database only.
- **Schedule**: To be implemented during Phase 1.

### Kafka / Message Bus
- **Description**: No messaging brokers are configured.
- **Schedule**: Deferred.
