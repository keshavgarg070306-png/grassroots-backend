# BUG-001: Baseline Maven Test Failures in Existing Codebase

## 1. Description & Scope
- **Date Discovered**: 2026-10-15 (Session 1 Baseline Audit)
- **Status**: Identified / Pending Director Approval for Resolution
- **Impact**: Running `mvn test` produces 9 test failures and 1 error out of 63 tests.

## 2. Root Cause Analysis
An inspection of `git status` reveals 26 uncommitted modified files in the working directory. Several services and controllers were modified without corresponding updates to unit/integration test assertions:

1. **`ShortlistServiceTest.getScoutsWhoShortlistedMe_HappyPath_ReturnsScoutConnections`**:
   - `ShortlistService.java` was modified to set `.athleteName(athlete.getUser().getName())` instead of the old hack `.athleteName(s.getScout().getName())`. The test asserts `expected: <Jose Scout> but was: <Jane Athlete>`.
2. **`AuthServiceTest` & `AuthControllerIntegrationTest`**:
   - An email OTP verification flow was partially integrated into `AuthService.java` (`emailVerified`, `OtpService`), altering error messages, registration flow, and mock dependencies (`athleteRepository` was null in `register_HappyPath_ReturnsAuthResponse`).
3. **`AthleteControllerIntegrationTest`**:
   - `GlobalExceptionHandler` was updated to map missing athlete profile exceptions to HTTP 400 Bad Request, whereas older integration tests expected HTTP 500 Internal Server Error.
4. **`UploadPipelineTest`**:
   - Video upload endpoint error status mappings shifted from 502/400 to 200 due to revised exception or mock handling.

## 3. What Was Tried
- Executed `mvn test` across all 63 unit/integration tests to establish the baseline.
- Isolated the failures to the modified working tree changes rather than the base commit.

## 4. Remediation Plan (To be executed in Task 1 of Phase 1)
- Either:
  - Option A: Realign the unit and integration tests to correctly reflect the new contract behaviors (e.g. `scoutName` vs `athleteName`, HTTP 400 instead of 500, and mocking `AthleteRepository` in `AuthServiceTest`).
  - Option B: Revert the uncommitted working-copy changes if the Director considers them obsolete or unwanted experiments.

## 5. Verification
- Target command: `mvn test`
- Expected: All 63 tests pass (`BUILD SUCCESS`, 0 failures, 0 errors).
