# Session Handover & System Status

> [!IMPORTANT]
> **MANDATORY**: Read this file FIRST at the start of every session. Update this file as you work, and finish every session with an updated handoff summary.

---

## 1. Current State (Session 1 Baseline Audit)

### Done
- Comprehensive repo exploration completed for both backend (`grassroots-radar`) and frontend (`grassroots-frontend`).
- System topology, libraries, database entities, security filters, WebSockets, and state architecture fully cataloged.
- Mandatory documentation framework established in `/docs` (`HANDOVER.md`, `DECISIONS.md`, `FLOW.md`, `ARCHITECTURE.md`, `CONSTRAINTS.md`, `TEST_CHECKLIST.md`, `ROLLBACK.md`).
- Baseline test execution conducted and existing issues categorized in `docs/bugs/BUG-001-baseline-test-failures.md`.

### In Progress / Up Next
- Frontend Kanban Board & Trial Inbox UI (`grassroots-frontend`).
- Integration smoke checks across React frontend and backend STOMP endpoints.

### Broken / Baseline Blockers
- **Existing Test Suite Failures**: Pre-existing uncommitted modifications in `AuthService.java`, `ShortlistService.java`, and `GlobalExceptionHandler.java` (cataloged in `docs/bugs/BUG-001-baseline-test-failures.md`). All 90 new tests for Tasks 1.1, 1.2, 1.3, and 1.4 passed cleanly (0 failures, 0 errors).

### Things to Avoid / Traps Identified
1. **Flyway circular dependency**: Do NOT enable `spring.jpa.defer-datasource-initialization=true` when Flyway is enabled; it causes a bean circular dependency with `entityManagerFactory`.
2. **IDOR vulnerabilities**: Always enforce entity ownership checks (`scout.id` vs `trial.scout.id`; `athlete.user.id` vs `trial.athlete.user.id`; `user.id` vs `notification.user.id`) in services, not just `@PreAuthorize` role checks.
3. **Double Trial Creation**: Always enforce active trial conflict checks (`PENDING`, `ACCEPTED`, `RESCHEDULE_REQUESTED`) before persisting new invites.
4. **PrePersist isRead override**: Do not set `isRead = false` unconditionally in `@PrePersist` on `Notification`, as it silently overrides explicit values.

---

## 2. Session Handoff Logs

### Session 3 (Task 1.2: Trial APIs with RBAC)
1. **What we did**: Built full REST APIs under `/api/trials` for scouts (create, list, cancel, complete, approve/reject reschedule) and athletes (list, accept, decline, request reschedule), integrated with `PipelineEntry` progression and Bean Validation.
2. **Verification results**: 22 new tests passed (11 unit tests in `TrialServiceTest` + 11 integration tests in `TrialControllerIntegrationTest`), covering 201 Created, 200 OK, 400 Bad Request, 403 Forbidden (wrong role and non-owner), 404 Not Found, and 409 Conflict.
3. **What's left**: Pipeline Kanban REST APIs (`GET /api/scout/pipeline` and stage patch), WebSocket live notifications, and frontend UI.
4. **What to watch out for**: Athlete ownership is keyed on `athlete.getUser().getId()`, matching the JWT subject ID.
5. **Model/Version used**: Gemini 3.8 Flash (Medium).

### Session 4 (Task 1.3: Pipeline REST APIs & Grouped Kanban View)
1. **What we did**: Implemented 7 REST endpoints under `/api/scout/pipeline` with a 2-query N+1-safe grouped Kanban view (`GET /grouped`) and server-side stage transitions (`PATCH /{id}/stage`).
2. **Verification results**: 24 tests passed (11 unit tests in `PipelineServiceTest` + 13 integration tests in `PipelineControllerIntegrationTest`).
3. **What's left**: Real-time WebSocket notifications (Task 1.4) and frontend Kanban UI (Task 1.5).
4. **What to watch out for**: Same-stage moves rejected with 409 Conflict; scouts cannot move or read entries owned by other scouts.
5. **Model/Version used**: Claude Sonnet 4.6 (Thinking).

### Session 5 (Task 1.4: In-App Notifications & Isolated WebSocket Delivery)
1. **What we did**: Implemented centralized `NotificationService`, Flyway `V3` schema (`reference_id` + composite indexes), domain text builders, REST inbox endpoints (`GET`, `GET /unread-count`, `PATCH/POST /{id}/read`, `PATCH/POST /read-all`), and wired trial/pipeline event triggers with failure isolation (`REQUIRES_NEW`).
2. **Verification results**: 27 new tests passed (18 unit in `NotificationServiceTest`, 9 integration in `NotificationControllerIntegrationTest`), live STOMP `NotificationWebSocketTest` passed, and full Phase 1 suite (90 tests) passed with 0 failures, 0 errors.
3. **What's left**: Frontend Kanban Board & Trial Inbox UI (`grassroots-frontend`).
4. **What to watch out for**: `PIPELINE_STAGE_CHANGED` is dispatched strictly for `SHORTLISTED` and `OFFERED` stages; notification failures never roll back primary trial/pipeline actions.
5. **Model/Version used**: Gemini 3.8 Flash (Medium).



