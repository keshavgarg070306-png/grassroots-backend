# Test Checklist & Verification Runbook

This document defines the exact commands to run and expected results before anything counts as done.
**Mandatory**: Run these commands and report real terminal output. Never claim success without evidence; clearly list what was NOT verified.

---

## 1. Backend Verification Suite (`c:\Users\asus\OneDrive\Desktop\whycoding\grassroots-radar`)

### 1.1 Compile Verification
```bash
mvn clean compile test-compile
```
- **Expected Result**: `BUILD SUCCESS`, 0 compilation errors or missing symbols.

### 1.2 Full Unit & Integration Test Suite
```bash
mvn test
```
- **Expected Result**: `BUILD SUCCESS`, all tests run with 0 Failures, 0 Errors, 0 Skipped.
- **Current Status**: **170 Tests Run, 0 Failures, 0 Errors, 0 Skipped (BUILD SUCCESS)**.
- All AI dependencies (`spring-ai-*`, `pgvector`, copilot/analysis endpoints) completely purged. All social platform test suites passing.

### 1.3 Target Subsystem Tests
- **Auth & JWT Flow**:
  ```bash
  mvn test -Dtest=AuthControllerIntegrationTest,AuthServiceTest,OtpServiceTest
  ```
- **Athlete Profiles**:
  ```bash
  mvn test -Dtest=AthleteControllerIntegrationTest,AthleteServiceTest
  ```
- **Shortlisting & Scout Operations**:
  ```bash
  mvn test -Dtest=ShortlistServiceTest
  ```
- **WebSockets & Real-Time Notifications**:
  ```bash
  mvn test -Dtest=NotificationWebSocketIntegrationTest
  ```
- **Redis Cache Operations**:
  ```bash
  mvn test -Dtest=RedisCacheTest
  ```

### 1.4 Code Coverage Verification (JaCoCo)
```bash
# Generated automatically after `mvn test`
# Inspect target/site/jacoco/index.html
```
- **Requirement**: No regression in overall branch and line coverage.

---

## 2. Frontend Verification Suite (`c:\Users\asus\OneDrive\Desktop\whycoding\grassroots-frontend`)

### 2.1 Static Analysis & Linting
```bash
npm run lint
```
- **Expected Result**: 0 errors. Warnings must be reviewed and justified.

### 2.2 Production Bundle Build Verification
```bash
npm run build
```
- **Expected Result**: Clean Vite build, chunk sizes within limits, no unresolved imports or JSX syntax errors.

---

## 3. End-to-End & Integration Smoke Checks

### 3.1 Backend Health & OpenAPI
- **Health Check**:
  ```bash
  curl -i http://localhost:8080/actuator/health
  # Expected: HTTP 200 {"status":"UP"}
  ```
- **Swagger UI**:
  ```
  http://localhost:8080/swagger-ui.html
  # Expected: Renders interactive OpenAPI 3.0 documentation
  ```

- **Expected**: Frame `CONNECTED` received with configured heartbeat (e.g. 10000ms).

---

## 4. Trial & Pipeline Endpoints Smoke Tests (Sample cURLs)

### 4.1 Scout Creates Trial Invitation
```bash
curl -X POST http://localhost:8080/api/trials \
  -H "Authorization: Bearer <SCOUT_JWT>" \
  -H "Content-Type: application/json" \
  -d '{
    "athleteId": 100,
    "scheduledTime": "2026-11-20T10:00:00",
    "location": "Cooperage Ground, Mumbai",
    "notes": "Bring turf boots and club kit"
  }'
# Expected: 201 Created + TrialResponse JSON with status "PENDING"
```

### 4.2 Scout Lists Trials
```bash
curl -X GET "http://localhost:8080/api/trials/scout?status=PENDING" \
  -H "Authorization: Bearer <SCOUT_JWT>"
# Expected: 200 OK + JSON array of trials
```

### 4.3 Athlete Lists Trials
```bash
curl -X GET "http://localhost:8080/api/trials/athlete?status=PENDING" \
  -H "Authorization: Bearer <ATHLETE_JWT>"
# Expected: 200 OK + JSON array of trials
```

### 4.4 Athlete Accepts Trial
```bash
curl -X PATCH http://localhost:8080/api/trials/1/accept \
  -H "Authorization: Bearer <ATHLETE_JWT>"
# Expected: 200 OK + TrialResponse with status "ACCEPTED"
```

### 4.5 Athlete Requests Reschedule
```bash
curl -X PATCH http://localhost:8080/api/trials/1/reschedule \
  -H "Authorization: Bearer <ATHLETE_JWT>" \
  -H "Content-Type: application/json" \
  -d '{
    "proposedTime": "2026-11-25T15:00:00",
    "reason": "School examination collision"
  }'
# Expected: 200 OK + status "RESCHEDULE_REQUESTED"
```

### 4.6 Scout Approves Reschedule
```bash
curl -X PATCH http://localhost:8080/api/trials/1/reschedule/approve \
  -H "Authorization: Bearer <SCOUT_JWT>"
# Expected: 200 OK + status "ACCEPTED" and updated scheduledTime
```

### 4.7 Scout Marks Trial Completed
```bash
curl -X PATCH http://localhost:8080/api/trials/1/complete \
  -H "Authorization: Bearer <SCOUT_JWT>"
# Expected: 200 OK + status "COMPLETED" (pipeline advances to TRIAL_DONE)
```

### 4.8 Scout Cancels Trial
```bash
curl -X PATCH http://localhost:8080/api/trials/1/cancel \
  -H "Authorization: Bearer <SCOUT_JWT>" \
  -H "Content-Type: application/json" \
  -d '{"reason": "Ground unavailable due to weather"}'
# Expected: 200 OK + status "CANCELLED"
```

---

## 5. In-App Notification & WebSocket Delivery Verification

### 5.1 Automated Test Suites
```bash
mvn test "-Dtest=NotificationWebSocketTest,NotificationServiceTest,NotificationControllerIntegrationTest"
```
- **Expected Result**: 28 tests pass (1 live WebSocket client test, 18 service unit tests, 9 controller integration tests).

### 5.2 Notification REST API Smoke Tests

#### 5.2.1 Get Unread Count
```bash
curl -X GET http://localhost:8080/api/notifications/unread-count \
  -H "Authorization: Bearer <USER_JWT>"
# Expected: 200 OK + {"unreadCount": N}
```

#### 5.2.2 List Notifications (Paginated)
```bash
curl -X GET "http://localhost:8080/api/notifications?page=0&size=20&unreadOnly=false" \
  -H "Authorization: Bearer <USER_JWT>"
# Expected: 200 OK + Page<NotificationResponse> (newest first)
```

#### 5.2.3 Mark Single Notification as Read
```bash
curl -X PATCH http://localhost:8080/api/notifications/1/read \
  -H "Authorization: Bearer <USER_JWT>"
# Expected: 200 OK + NotificationResponse with isRead: true
# If id belongs to another user: 403 Forbidden
# If id does not exist: 404 Not Found
```

#### 5.2.4 Mark All Notifications as Read
```bash
curl -X PATCH http://localhost:8080/api/notifications/read-all \
  -H "Authorization: Bearer <USER_JWT>"
# Expected: 200 OK
```

### 5.3 Manual Verification of Live WebSocket Delivery
To verify live push delivery in real time:
1. Open a browser or WebSocket/STOMP tool (e.g. Chrome DevTools Console, Postman WebSocket, or `wscat`):
   ```javascript
   // In browser console with SockJS & STOMP client:
   const socket = new SockJS('http://localhost:8080/ws');
   const stompClient = Stomp.over(socket);
   stompClient.connect({ 'Authorization': 'Bearer <ATHLETE_JWT>' }, frame => {
       console.log('Connected: ' + frame);
       // Subscribe to user channel (e.g. userId = 2)
       stompClient.subscribe('/topic/notifications/2', message => {
           console.log('RECEIVED NOTIFICATION:', JSON.parse(message.body));
       });
   });
   ```
2. In a separate terminal or HTTP client, trigger a trial or pipeline stage update:
   ```bash
   curl -X POST http://localhost:8080/api/trials ...
   ```
3. Observe the console: a STOMP frame arrives immediately at `/topic/notifications/2` with title `"New Trial Invitation"` and payload containing `referenceId`.


