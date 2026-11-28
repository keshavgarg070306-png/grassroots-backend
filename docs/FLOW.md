# Execution & Data Flow Specifications

This document tracks how execution and data travel across the system: controllers, services, repositories, WebSocket brokers, and frontend state.
**Mandatory**: Before starting any task, verify and update the path that the current task modifies.

---

## 1. Authentication Flow

### Local User Registration & Login
```mermaid
sequenceDiagram
    autonumber
    actor User as Client (Browser)
    participant AuthCtrl as AuthController
    participant AuthSvc as AuthService
    participant UserRepo as UserRepository
    participant JwtUtil as JwtUtil
    participant DB as Database (Postgres/H2)

    User->>AuthCtrl: POST /api/auth/register (name, email, password, role)
    AuthCtrl->>AuthSvc: register(RegisterRequest)
    AuthSvc->>UserRepo: findByEmail(email)
    UserRepo-->>AuthSvc: (null or existing)
    AuthSvc->>UserRepo: save(User with BCrypt hash)
    UserRepo->>DB: INSERT into users
    AuthSvc->>JwtUtil: generateToken(email, role)
    AuthSvc-->>AuthCtrl: AuthResponse(token, role, name, id)
    AuthCtrl-->>User: HTTP 200 / 201 + JSON
```

### JWT Request Interception & RBAC Filter Flow
```mermaid
sequenceDiagram
    autonumber
    actor Client as Authenticated Client
    participant Filter as JwtFilter
    participant JwtUtil as JwtUtil
    participant UserDetails as CustomUserDetailsService
    participant SecContext as SecurityContextHolder
    participant Endpoint as Target Controller

    Client->>Filter: HTTP Request + Header `Authorization: Bearer <token>`
    Filter->>JwtUtil: extractEmail(token)
    Filter->>UserDetails: loadUserByUsername(email)
    UserDetails-->>Filter: UserDetails (authorities: ROLE_ATHLETE / ROLE_SCOUT)
    Filter->>JwtUtil: isTokenValid(token, userEmail)
    Filter->>SecContext: setAuthentication(UsernamePasswordAuthenticationToken)
    Filter->>Endpoint: Proceed chain with verified authorities
```

---

## 2. Scout Search & Shortlist Flow

```mermaid
sequenceDiagram
    autonumber
    actor Scout as Scout User
    participant SCtrl as ShortlistController
    participant SSvc as ShortlistService
    participant SRepo as ShortlistRepository
    participant NotifSvc as NotificationService
    participant STOMP as SimpMessagingTemplate
    actor Athlete as Athlete User

    Scout->>SCtrl: POST /api/scout/shortlist/{athleteId}
    SCtrl->>SSvc: addToShortlist(scoutUser, athleteId, ShortlistRequest)
    SSvc->>SRepo: save(Shortlist entity)
    SSvc->>NotifSvc: createAndSendNotification(athleteUser, "SHORTLIST", "Scout shortlisted you")
    NotifSvc->>DB: INSERT into notifications
    NotifSvc->>STOMP: convertAndSend("/topic/notifications/{athleteUserId}", payload)
    STOMP-->>Athlete: Real-time STOMP frame received in NotificationContext
    SSvc-->>SCtrl: ShortlistResponse
    SCtrl-->>Scout: HTTP 200 OK
```

---

## 3. Real-Time WebSocket Notification Flow

```mermaid
sequenceDiagram
    autonumber
    actor Client as React Client (NotificationContext)
    participant WS as WebSocket Handshake (/ws)
    participant Broker as STOMP Broker (/topic)
    participant Template as SimpMessagingTemplate

    Client->>WS: HTTP GET /ws/websocket (Upgrade: websocket, Bearer JWT)
    WS-->>Client: Handshake 101 Switching Protocols
    Client->>Broker: CONNECT (STOMP frame)
    Broker-->>Client: CONNECTED
    Client->>Broker: SUBSCRIBE /topic/notifications/{userId}
    Note over Broker,Client: Connection persistent with 4000ms heartbeats
    Template->>Broker: Send notification DTO to /topic/notifications/{userId}
    Broker->>Client: MESSAGE (JSON payload)
    Note over Client: NotificationContext appends to notification state, increments badge
```

---

## 4. Phase 1 Planned Modifications (Talent Pipeline & Trials)

The upcoming Phase 1 tasks will extend and modify this flow:

### 4.1 Pipeline Stage Transition Flow (To Be Implemented)
```
Scout moves Kanban card
  -> Frontend dispatch `pipelineService.updateStage(shortlistId, newStage)`
  -> `PipelineController.updateStage(...)` [Check @PreAuthorize("hasRole('SCOUT')")]
  -> `PipelineService.transitionStage(shortlistId, newStage, scoutUser)`
  -> Validate transition rules: SPOTTED -> INVITED -> TRIAL_DONE -> SHORTLISTED -> OFFERED
  -> Persist new stage & audit record in DB
  -> Trigger `NotificationService`
  -> Push STOMP event to `/topic/notifications/{athleteUserId}`
  -> Return updated `PipelineCardDTO`
```

### 4.2 Trial Invitation Lifecycle Flow (To Be Implemented)
```
Scout creates Trial Invite
  -> POST /api/trials/invitations (date, location, pitch, terms)
  -> Check Scout role & authorization
  -> Save `TrialInvitation` entity (Status: PENDING)
  -> Transition Shortlist Pipeline to `INVITED`
  -> Push real-time notification to Athlete
Athlete receives Invite
  -> Athlete acts: ACCEPT | DECLINE | RESCHEDULE_REQUEST
  -> PATCH /api/trials/invitations/{id}/response
  -> Update `TrialInvitation` state
  -> Update Pipeline stage if appropriate
  -> Push STOMP notification back to Scout
```

---

## 5. Task 1.1 Active Path: Trial & Pipeline Data Model & Stage Transitions

Task 1.1 directly establishes the following persistence and validation paths:

```mermaid
sequenceDiagram
    autonumber
    participant App as Spring Boot Startup
    participant Flyway as Flyway Migration Engine
    participant DB as Postgres / H2 Database
    participant Service as PipelineTransitionService
    participant EntryRepo as PipelineEntryRepository
    participant HistRepo as PipelineStageHistoryRepository
    participant TrialRepo as TrialRepository

    App->>Flyway: Migrate on startup
    Flyway->>DB: Apply V1 (Baseline) & V2 (Pipeline, History, Trials)
    Note over Service: Validates state machine rules in one place
    Service->>Service: validateTransition(fromStage, toStage)
    Service->>EntryRepo: save(PipelineEntry)
    EntryRepo->>DB: INSERT / UPDATE pipeline_entries
    Service->>HistRepo: save(PipelineStageHistory)
    HistRepo->>DB: INSERT pipeline_stage_history
    Service->>TrialRepo: save(Trial)
    TrialRepo->>DB: INSERT trials
```

---

## 6. Task 1.2 Execution Paths: Trial APIs with RBAC

### 6.1 Scout Creates Trial Invitation
```mermaid
sequenceDiagram
    autonumber
    actor Scout as Authenticated Scout
    participant Ctrl as TrialController
    participant Svc as TrialService
    participant PipeSvc as PipelineTransitionService
    participant AthRepo as AthleteRepository
    participant PipeRepo as PipelineEntryRepository
    participant TrialRepo as TrialRepository

    Scout->>Ctrl: POST /api/trials (CreateTrialRequest)
    Note over Ctrl: @PreAuthorize("hasRole('SCOUT')") + @Valid
    Ctrl->>Svc: createTrial(request)
    Svc->>AthRepo: findById(athleteId)
    AthRepo-->>Svc: Athlete
    Svc->>TrialRepo: findActiveTrial(scoutId, athleteId)
    Note over Svc: If active trial exists -> 409 Conflict
    Svc->>PipeRepo: findByScoutIdAndAthleteId(scoutId, athleteId)
    alt No PipelineEntry exists
        Svc->>PipeRepo: save(PipelineEntry currentStage=INVITED)
    else Exists in SPOTTED
        Svc->>PipeSvc: transitionStage(entry, INVITED, scout, "Trial invitation created")
    end
    Svc->>TrialRepo: save(Trial status=PENDING, scheduledTime, location)
    TrialRepo-->>Svc: Persisted Trial
    Svc-->>Ctrl: TrialResponse
    Ctrl-->>Scout: HTTP 201 Created
```

### 6.2 Athlete Responds to Trial Invitation
```mermaid
sequenceDiagram
    autonumber
    actor Athlete as Authenticated Athlete
    participant Ctrl as TrialController
    participant Svc as TrialService
    participant TrialRepo as TrialRepository

    Athlete->>Ctrl: PATCH /api/trials/{id}/accept (or /decline or /reschedule)
    Note over Ctrl: @PreAuthorize("hasRole('ATHLETE')")
    Ctrl->>Svc: acceptTrial(id) / declineTrial(id) / requestReschedule(id, req)
    Svc->>TrialRepo: findById(id)
    Note over Svc: Verify trial.athlete.user.id == currentUserId (else 403 Forbidden)
    Note over Svc: Verify trial.status == PENDING (else 409 Conflict)
    Svc->>TrialRepo: save(Trial with updated status / proposedTime)
    Svc-->>Ctrl: TrialResponse
    Ctrl-->>Athlete: HTTP 200 OK
```

### 6.3 Scout Reschedule Approval & Lifecycle Management
```mermaid
sequenceDiagram
    autonumber
    actor Scout as Authenticated Scout
    participant Ctrl as TrialController
    participant Svc as TrialService
    participant PipeSvc as PipelineTransitionService
    participant TrialRepo as TrialRepository

    Scout->>Ctrl: PATCH /api/trials/{id}/reschedule/approve (or /reject, /cancel, /complete)
    Note over Ctrl: @PreAuthorize("hasRole('SCOUT')")
    Ctrl->>Svc: approveReschedule(id) / completeTrial(id) / cancelTrial(id)
    Svc->>TrialRepo: findById(id)
    Note over Svc: Verify trial.scout.id == currentUserId (else 403 Forbidden)
    alt Complete Trial
        Note over Svc: Verify status == ACCEPTED
        Svc->>PipeSvc: transitionStage(entry, TRIAL_DONE, scout, "Trial completed")
        Svc->>TrialRepo: save(Trial status=COMPLETED)
    else Approve Reschedule
        Note over Svc: Verify status == RESCHEDULE_REQUESTED
        Svc->>TrialRepo: save(Trial scheduledTime=rescheduledTime, status=ACCEPTED)
    else Cancel Trial
        Svc->>TrialRepo: save(Trial status=CANCELLED)
    end
    Svc-->>Ctrl: TrialResponse
    Ctrl-->>Scout: HTTP 200 OK
```



---

## 7. Task 1.3 Execution Paths: Pipeline APIs

### 7.1 Scout Adds Athlete to Pipeline (SPOTTED)
POST /api/scout/pipeline
  -> PipelineController (@PreAuthorize SCOUT)
  -> PipelineService.addToPipeline(request)
  -> AthleteRepository.findById(athleteId) — 404 if missing
  -> PipelineEntryRepository.existsByScoutIdAndAthleteId — 409 if duplicate
  -> PipelineEntryRepository.save(PipelineEntry currentStage=SPOTTED)
  -> PipelineStageHistoryRepository.save(fromStage=null, toStage=SPOTTED)
  -> HTTP 201 PipelineEntryResponse

### 7.2 Grouped Kanban View (2 DB queries, no N+1)
GET /api/scout/pipeline/grouped
  -> PipelineService.getGroupedPipeline()
  -> Query 1: PipelineEntryRepository.findAllByScoutIdWithAthleteAndUser
             JPQL JOIN FETCH p.athlete a JOIN FETCH a.user u (single SQL)
  -> Query 2: TrialRepository.findLatestTrialStatusByEntryIds(all IDs)
             Returns Map<entryId, TrialStatus> in one SQL round-trip
  -> Service groups by PipelineStage using EnumMap (all 5 keys seeded)
  -> HTTP 200 Map<PipelineStage, List<PipelineCardResponse>>

### 7.3 Scout Moves Stage
PATCH /api/scout/pipeline/{id}/stage
  -> PipelineService.moveStage(id, MoveStageRequest)
  -> PipelineEntryRepository.findById — 404 if missing
  -> assertScoutOwnership — 403 if not owner
  -> Same-stage guard — 409 immediately
  -> PipelineTransitionService.transitionStage — 409 if illegal jump
  -> HTTP 200 PipelineEntryResponse

---

## 8. Task 1.4 Execution Paths: In-App Notifications & Real-Time WebSocket Delivery

### 8.1 Event Trigger & Propagation Flow
```mermaid
sequenceDiagram
    autonumber
    actor Caller as Scout or Athlete
    participant Service as TrialService / PipelineService
    participant NotifSvc as NotificationService
    participant NotifRepo as NotificationRepository
    participant Broker as SimpMessagingTemplate (/ws)
    actor Recipient as Athlete or Scout (Browser)

    Caller->>Service: Trigger Action (e.g. create trial, accept, move stage)
    Service->>Service: Persist primary entity mutation (Trial / PipelineEntry)
    Service->>NotifSvc: notifyX(trial / entry, details)
    Note over NotifSvc: Builds authoritative title & message text
    Note over NotifSvc: Runs in isolated transaction / try-catch
    NotifSvc->>NotifRepo: save(Notification recipient, type, title, message, refId)
    NotifSvc->>Broker: convertAndSend("/topic/notifications/" + recipientId, payload)
    alt Recipient Connected
        Broker-->>Recipient: STOMP MESSAGE frame received in real time
    else Recipient Offline
        Note over NotifSvc: Saved in DB with is_read=false; fetched on next login
    end
    Service-->>Caller: HTTP 200/201 (Primary action succeeds regardless of WS outcome)
```

### 8.2 In-App Notification REST Query & Mutation Lifecycle
```mermaid
sequenceDiagram
    autonumber
    actor User as Authenticated User
    participant Ctrl as NotificationController
    participant Svc as NotificationService
    participant Repo as NotificationRepository

    User->>Ctrl: GET /api/notifications?page=0&size=20&unreadOnly=false
    Ctrl->>Svc: getMyNotifications(pageable, unreadOnly)
    Svc->>Repo: findByUserId (or findByUserIdAndIsReadFalse) with Pageable
    Repo-->>Svc: Page<Notification>
    Svc-->>Ctrl: Page<NotificationResponse>
    Ctrl-->>User: HTTP 200 OK

    User->>Ctrl: GET /api/notifications/unread-count
    Ctrl->>Svc: getUnreadCount()
    Svc->>Repo: countByUserIdAndIsReadFalse(userId)
    Repo-->>Svc: long count
    Svc-->>Ctrl: UnreadCountResponse
    Ctrl-->>User: HTTP 200 OK (unreadCount)

    User->>Ctrl: PATCH /api/notifications/{id}/read
    Ctrl->>Svc: markAsRead(id)
    Svc->>Repo: findById(id)
    Note over Svc: Verify notification.user.id == currentUserId (403 if mismatch, 404 if missing)
    Svc->>Repo: save(isRead = true)
    Svc-->>Ctrl: NotificationResponse
    Ctrl-->>User: HTTP 200 OK

    User->>Ctrl: PATCH /api/notifications/read-all
    Ctrl->>Svc: markAllAsRead()
    Svc->>Repo: markAllAsReadForUser(userId)
    Ctrl-->>User: HTTP 200 OK (updated count = 0)
```

---

## 9. Task 1.5 Execution Paths: Design Tokens & Theme Flow

### 9.1 CSS Variables -> Tailwind v4 Theme -> Base Components
```mermaid
graph TD
    subgraph Tokens ["1. Design Tokens (CSS Custom Properties)"]
        DarkTokens[":root / .dark CSS variables<br/>--background, --foreground, --card, --accent (#C6FF3D), --radius"]
        LightTokens[":root (without .dark) CSS variables<br/>Light surface, high-contrast text, dark-lime text accents"]
    end

    subgraph Tailwind ["2. Tailwind v4 CSS-First Architecture"]
        ThemeBlock["@theme in index.css<br/>--color-background, --color-accent, --font-heading"]
        Utilities["Tailwind Utilities<br/>bg-background, text-foreground, bg-accent, text-accent-foreground, font-heading"]
    end

    subgraph Components ["3. Component Layer"]
        CnHelper["cn() helper (clsx + tailwind-merge)"]
        BaseUI["shadcn base components<br/>Button, Input, Card, Badge, Dialog, Tabs, DropdownMenu..."]
        CustomUI["Custom Domain UI<br/>PlayerCard, VerifiedBadge, ThemeToggle"]
    end

    subgraph Screens ["4. Visual Layer"]
        DevCatalog["/design-system (Dev-Only Catalog)"]
        FeatureScreens["Feature Screens (v2 Kanban & Inboxes)"]
    end

    DarkTokens --> ThemeBlock
    LightTokens --> ThemeBlock
    ThemeBlock --> Utilities
    Utilities --> CnHelper
    CnHelper --> BaseUI
    BaseUI --> CustomUI
    CustomUI --> DevCatalog
    CustomUI --> FeatureScreens
```

### 9.2 Anti-Flash Theme Hydration Flow
```
1. HTML parser encounters inline script in <head>
2. Reads localStorage.getItem('gr-theme') or matches system prefers-color-scheme
3. Immediately sets <html class="dark" data-theme="dark"> synchronously BEFORE render
4. ZERO Flash of Unstyled Content (FOUC)
5. React mounts ThemeProvider and subscribes to theme toggles via class & attribute mutation
```


