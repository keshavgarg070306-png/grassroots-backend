# Rollback Procedures & Safeguards

This document tracks how to safely reverse risky changes, restore specific files, and re-verify system integrity.

---

## 1. Golden Baseline Checkpoints

- **Initial Commit Hash (main)**:
  `git rev-parse HEAD` -> Current main baseline commit.
- **Backend Branch**: `main`
- **Frontend Branch**: `main`

---

## 2. Standard Rollback Playbooks

### Playbook A: Revert Specific Uncommitted Working-Copy Changes
If a task fails testing or introduces unexpected regressions before commit:
```bash
# Revert specific modified files without touching others:
git restore <path/to/modified/file>

# Revert all working tree changes back to HEAD (DESTRUCTIVE - requires Director approval):
# git restore .
```

### Playbook B: Revert an Approved Feature Commit
If an already-committed feature causes regression:
```bash
# Create a reverse commit preserving full history:
git revert <commit-hash> --no-edit

# Clean build artifacts:
mvn clean test-compile
```

### Playbook C: Database Schema Migration Rollback (Flyway)
- Since Flyway scripts are forward-only (`V<version>__<description>.sql`), create an explicit rollback migration:
  `V<version+1>__revert_<description>.sql`
- Re-run test suite to ensure clean schema rebuild:
  ```bash
  mvn test
  ```

---

## 3. Post-Rollback Verification Checklist
Whenever a rollback is performed:
1. Run `mvn clean test-compile` to ensure compiler passes.
2. Run `mvn test` to verify no lingering broken dependencies.
3. Check `git status` to ensure working directory is clean.
4. Log the rollback event in `/docs/ROLLBACK.md` and `/docs/HANDOVER.md`.

---

## 4. Task 1.1 Specific Rollback Path (Trial & Pipeline Data Model)

If Task 1.1 needs to be reverted:
1. **Files to delete**:
   ```bash
   rm src/main/resources/db/migration/V1__initial_schema.sql
   rm src/main/resources/db/migration/V2__trial_and_pipeline.sql
   rm src/main/java/com/grassroots/entity/PipelineStage.java
   rm src/main/java/com/grassroots/entity/TrialStatus.java
   rm src/main/java/com/grassroots/entity/PipelineEntry.java
   rm src/main/java/com/grassroots/entity/PipelineStageHistory.java
   rm src/main/java/com/grassroots/entity/Trial.java
   rm src/main/java/com/grassroots/repository/PipelineEntryRepository.java
   rm src/main/java/com/grassroots/repository/PipelineStageHistoryRepository.java
   rm src/main/java/com/grassroots/repository/TrialRepository.java
   rm src/main/java/com/grassroots/exception/InvalidStageTransitionException.java
   rm src/main/java/com/grassroots/service/PipelineTransitionService.java
   rm src/test/java/com/grassroots/service/PipelineTransitionServiceTest.java
   rm src/test/java/com/grassroots/repository/PipelineRepositoryTest.java
   ```
2. **Files to restore**:
   ```bash
   git checkout pom.xml src/main/resources/application.properties src/main/resources/application-prod.properties
   ```
3. **Re-verification**:
   ```bash
   mvn clean test-compile
   ```

