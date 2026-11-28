# Architecture & Engineering Decision Records (ADRs)

This file tracks every meaningful architectural and technical decision made across the Grassroots Radar project.
**Format**: What, Why, Alternatives Rejected, Tradeoffs Accepted, Date, and Model/Version.

---

## ADR-001: Repository Segregation & Multi-Repo Topology
- **Date**: 2026-10-15
- **Model / Version**: Gemini 3.8 Flash (Medium)
- **Status**: Accepted
- **What**: Grassroots Radar is structured as two decoupled sibling repositories: `grassroots-radar` (`grassroots-backend`) for the Spring Boot backend, and `grassroots-frontend` for the React/TypeScript/Vite frontend.
- **Why**: Keeps the build toolchains independent (Maven/Java 22 vs. Vite/Node/NPM), avoids mixed commit histories, and matches the deployed container boundaries (independent backend and frontend containers).
- **Alternatives Rejected**: Merging into a mono-repo under Maven or npm workspaces. Rejected because it would disrupt active git origins and production CI/CD pipelines already configured on GitHub/Render/Vercel.
- **Tradeoffs Accepted**: Cross-cutting full-stack features require synchronized changes across two git trees.

---

## ADR-002: Adoption of Flyway for Versioned Database Migrations (Proposed)
- **Date**: 2026-10-15
- **Model / Version**: Gemini 3.8 Flash (Medium)
- **Status**: Proposed (Awaiting Director Approval)
- **What**: Introduce `org.flywaydb:flyway-core` and `org.flywaydb:flyway-database-postgresql` into `pom.xml`, creating SQL version scripts (`V1__initial_schema.sql`, `V2__pipeline_and_trials.sql`) in `src/main/resources/db/migration`. Set `spring.jpa.hibernate.ddl-auto=validate` for production and `create-drop`/`validate` for tests.
- **Why**: Currently, production relies on `spring.jpa.hibernate.ddl-auto=update`, which carries severe risks of untracked schema mutations, table locking, and failure to track index/constraint changes. Flyway guarantees deterministic, auditable, and rollback-traceable schema evolution.
- **Alternatives Rejected**:
  - Liquibase: More verbose XML/YAML changelogs with steeper overhead for this team.
  - Continued Hibernate `ddl-auto=update`: Violates the core project constraint and leads to state drift.
- **Tradeoffs Accepted**: Adding one Maven dependency (`flyway-core`). Requires maintaining explicit SQL scripts for all schema changes going forward.

---

## ADR-003: Formalization of the `/docs` Governance System
- **Date**: 2026-10-15
- **Model / Version**: Gemini 3.8 Flash (Medium)
- **Status**: Accepted
- **What**: Codify project state, constraints, execution flows, and test checklists inside `/docs/` with mandatory pre-task and post-task reviews.
- **Why**: Prevents assumption-driven drift, guarantees reproducible development sessions, enforces strict rollback points, and gives the Director explicit checkpoints.
- **Alternatives Rejected**: Ad-hoc chat updates or unstructured PR descriptions.
- **Tradeoffs Accepted**: Requires disciplined documentation maintenance at every step of development.

---

## ADR-004: Deferral of Apache Kafka in Favor of In-Process Asynchrony & DB Outbox
- **Date**: 2026-10-15 (Adopted from prior architecture audit)
- **Model / Version**: Gemini 3.8 Flash (Medium)
- **Status**: Accepted
- **What**: Defer Apache Kafka infrastructure. Use Spring `@Async` for non-critical decoupled jobs (video analysis triggers) and transactional outbox/notifications table for guaranteed delivery.
- **Why**: Eliminates infrastructure overhead (Zookeeper/KRaft, dedicated broker clusters) and distributed systems bugs at the current product scale.
- **Alternatives Rejected**: Full Kafka cluster setup.
- **Tradeoffs Accepted**: In-memory task queues cannot guarantee survivability across sudden JVM crashes unless combined with database status tracking (`PENDING`/`FAILED`).

---

## ADR-005: Task 1.1 Trial & Pipeline Data Model and State Machine Design
- **Date**: 2026-10-15
- **Model / Version**: Gemini 3.8 Flash (Medium)
- **Status**: Implemented & Verified
- **What**: Established separate normalized entities and tables for `PipelineEntry` (`pipeline_entries`), `PipelineStageHistory` (`pipeline_stage_history`), and `Trial` (`trials`) with SQL migrations managed by Flyway (`V1__initial_schema.sql` and `V2__trial_and_pipeline.sql`). Centralized all state transition rules in `PipelineTransitionService`.
- **Why**: Keeps stage transitions strictly audited, prevents illegal jumps (e.g. `SPOTTED` -> `OFFERED`), preserves existing `shortlists` table without breaking legacy queries, and guarantees deterministic migrations across both in-memory H2 and production PostgreSQL.
- **Alternatives Rejected**:
  - Overloading the legacy `shortlists` table directly with trial scheduling columns: Rejected because trials have their own multi-event lifecycle (`PENDING`, `ACCEPTED`, `DECLINED`, etc.) and a scout may run multiple trials with the same prospect.
  - Hardcoding transition checks inside controllers: Rejected to preserve strict layering and ensure domain logic is centralized in the service layer.
- **Tradeoffs Accepted**: Additional tables and foreign keys require joins, but provide 100% auditable history and referential integrity.

---

## ADR-006: Task 1.2 Trial APIs, Role & Ownership RBAC, and Pipeline Integration
- **Date**: 2026-10-15
- **Model / Version**: Gemini 3.8 Flash (Medium)
- **Status**: Implemented & Verified
- **What**: Built REST endpoints for physical trial invitations and athlete responses under `/api/trials` with method-level Spring Security `@PreAuthorize("hasRole('...')")` and service-level entity ownership verification. Linked trial creation directly to the pipeline by automatically creating or moving `PipelineEntry` to `INVITED` and updating audit history, and moving to `TRIAL_DONE` upon completion.
- **Why**: Guarantees zero unauthorized access or tampering (scouts can only mutate their own trials; athletes can only respond to their own invites), prevents duplicate active trial conflicts (409 Conflict), and maintains automatic synchronization between trial events and the recruit pipeline Kanban board.
- **Alternatives Rejected**:
  - Relying solely on URL path parameters without ownership checks: Rejected as an insecure direct object reference (IDOR) vulnerability.
  - Allowing direct stage skipping: Rejected to maintain strict recruitment pipeline discipline.
- **Tradeoffs Accepted**: Dual-layer verification (Spring Security role + service ownership check) adds minimal query overhead but provides bulletproof security.

---

## ADR-007: Task 1.3 Pipeline APIs — 2-Query N+1-Safe Grouped Endpoint Strategy
- **Date**: 2026-10-15
- **Model / Version**: Claude Sonnet 4.6 (Thinking)
- **Status**: Implemented & Verified
- **What**: Built 7 REST endpoints under `/api/scout/pipeline` for the full talent pipeline lifecycle. For the `GET /grouped` Kanban endpoint, implemented a 2-query strategy: (1) a JPQL `JOIN FETCH` query loading all pipeline entries with their `Athlete` and `User` associations in a single SQL round-trip; (2) a bulk `findLatestTrialStatusByEntryIds` query returning trial statuses for all entry IDs in one SQL round-trip. Total: 2 DB calls regardless of pipeline size.
- **Why**: A naïve implementation would generate N+1 queries — one SELECT per entry to load `Athlete`, then per `Athlete` to load `User`, then per entry for its latest trial. With a scout managing 50+ athletes, this becomes 150+ queries per page load. The 2-query strategy scales to thousands of entries.
- **Alternatives Rejected**:
  - Single JPQL query with correlated subquery for trial status: Rejected because H2 and PostgreSQL handle correlated subqueries in SELECT clauses differently, risking test/prod divergence.
  - Hibernate `@EntityGraph`: Rejected to avoid adding a `trials` collection to `PipelineEntry` entity (would introduce a bidirectional association that complicates the schema).
  - Eager fetching via `FetchType.EAGER` on associations: Rejected as it causes uncontrolled loading everywhere the entity is used.
- **Tradeoffs Accepted**: The bulk trial-status query uses a correlated subquery in the WHERE clause (not SELECT), which is ANSI SQL and safe for both H2 and PostgreSQL. The 2-query strategy is slightly more complex than a single join but completely decoupled from the entity graph.

---

## ADR-008: Task 1.4 In-App Notifications & Non-Blocking Isolated WebSocket Delivery
- **Date**: 2026-10-15
- **Model / Version**: Gemini 3.8 Flash (Medium)
- **Status**: Implemented & Verified
- **What**: Implemented centralized in-app notification infrastructure: Flyway migration `V3__notification_reference_and_indexes.sql` (adding `reference_id` and composite indexes `(user_id, is_read)` and `(user_id, created_at DESC)`), `NotificationService` with authoritative domain text builders for trial and pipeline stage changes, `NotificationController` with paginated inbox (`GET /api/notifications`), unread badge counter (`GET /api/notifications/unread-count`), and ownership-guarded read state mutations (`PATCH /api/notifications/{id}/read`, `PATCH /api/notifications/read-all`). Reused existing WebSocket STOMP endpoint `/ws` and broker `/topic/notifications/{userId}`.
- **Why**: Prevents notification failures (such as a dropped WebSocket connection, STOMP timeout, or database lock) from failing or rolling back the primary business transaction (creating trials, approving reschedules, advancing pipeline stages). Ensures athlete and scout inboxes are fully synced and immutable audit records of all interactions are maintained.
- **Alternatives Rejected**:
  - Building notification strings inside `TrialService` and `PipelineService`: Rejected to prevent domain logic leakage and ensure formatting consistency.
  - Adding an external messaging broker (e.g. RabbitMQ, Kafka): Rejected as unnecessary operational overhead for in-process WebSocket broadcasting.
  - Synchronous push within the caller's transaction without isolation: Rejected because client network drops could abort trial scheduling.
- **Tradeoffs Accepted**: Isolated transaction propagation (`REQUIRES_NEW`) with try-catch swallows delivery failures to protect the main action, meaning in the rare event of a database write failure on the notification table, the notification record is lost while the trial survives.

