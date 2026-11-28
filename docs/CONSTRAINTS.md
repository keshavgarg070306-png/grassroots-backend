# Project Constraints & Guardrails

This document defines the non-negotiable architectural, security, and process constraints for Grassroots Radar.
**Mandatory**: Re-read this document before planning or implementing any task.

---

## 1. Authentication & Security
- **Auth Flow Integrity**: Do NOT touch the existing JWT / Google OAuth 2.0 authentication flow except to add explicit roles or permissions that are approved in the task plan.
- **Role-Based Access Control (RBAC)**: All role checks (`ATHLETE`, `SCOUT`, `ADMIN`) must be strictly enforced on the backend (e.g. `@PreAuthorize("hasRole('...')")`), never solely hidden or guarded in the frontend UI.
- **Secrets Management**: Never hardcode secrets, API keys, or credentials. Always read from environment variables (`.env` locally, environment configs in production).
- **Statelessness**: Auth remains stateless via JWTs.

## 2. Feature Evolution & Preservation
- **Extend, Don't Rewrite**: Do not rewrite or delete existing working features; extend them cleanly.
- **No Unapproved Dependencies**: Never introduce a new backend library (`pom.xml`) or frontend dependency (`package.json`) without explicit approval from the Director, accompanied by a one-line justification.
- **Scope Discipline**: Implement strictly within the approved v2 feature scope:
  - *In scope*: Trial invitations, shortlist pipeline (Spotted -> Invited -> Trial Done -> Shortlisted -> Offered), structured feedback, scout verification queue, reports/disputes, immutable audit log, stage-change notifications, structured chat messages, RBAC (Athlete, Scout, Admin).
  - *Out of scope*: Video upload/AI tagging (preserve existing, don't expand), similar-player search, payments, WhatsApp/SMS.

## 3. Architecture & Layering
- **Strict Layering**: Follow the established pattern: `Controller -> Service -> Repository`.
  - Controllers handle HTTP routing, request validation, and status mapping only. No business logic in controllers.
  - Services encapsulate business domain logic and transactions (`@Transactional`).
  - Repositories encapsulate Spring Data JPA queries.
- **DTO Encapsulation**: Always use DTOs for requests and responses. Never expose raw JPA entities directly to API clients.
- **Database Schema Management**: All database changes must be executed via migrations (Flyway). Never modify or mutate the schema manually or rely on `hibernate.ddl-auto=update` in production.
- **Destructive Operations Prohibited**: Do NOT execute destructive commands (dropping databases, git force-pushes, mass deletions) without explicit written approval from the Director.

## 4. Engineering Habits & Workflow
- **One Logical Change Per Request**: If a task is larger than one logical change, split it and propose the breakdown first.
- **Approval Gate**: Follow the mandatory workflow: `READ -> PLAN -> STOP & WAIT FOR APPROVAL -> IMPLEMENT -> SHOW DIFF -> TEST -> DOCUMENT -> HANDOFF`. Never write feature code before explicit approval.
- **Non-Obvious Code Comments**: Comment non-obvious logic explaining *intent and flow* (what this block is for, what calls it, what it assumes). Do not restate what the syntax does.
- **Verification Evidence**: Never claim success without evidence. Run commands, show actual terminal output, and explicitly list what was NOT verified.
- **Design System Fidelity**: All new frontend features must be built directly using the new design system (Tailwind tokens, CSS variables, dark sports aesthetic, shadcn/ui-inspired primitives).
