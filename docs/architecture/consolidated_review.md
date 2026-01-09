# Consolidated Architecture Review & Remediation Plan

**Date:** January 9, 2026
**Status:** Actionable

---

## Executive Summary
The Orchestra system demonstrates a robust conceptual architecture with a clear separation of concerns (Control Plane vs. Data Plane) and an elegant event-driven design. However, multiple reviews have identified critical scalability and reliability flaws that classify the current implementation as **prototype-grade**. It is not yet production-ready.

**Consensus Rating:** ~5.75/10

---

## Critical Issues (Must Fix)

### 1. Scalability: The Polling Bottleneck
**Severity:** Critical
- **Issue:** `OrchestrationService.pollTasks()` uses `taskRepository.findAll()` and filters in memory.
- **Impact:** Performance degrades linearly ($O(N)$) with task count. The system will collapse under load (>100 tasks).
- **Fix:** Implement `TaskRepository.findByStatus(Status)` with indexing and pagination/limiting.

### 2. Reliability: Transaction Boundaries
**Severity:** Critical
- **Issue:** `pollTasks()` is annotated with `@Transactional`, wrapping blocking network I/O (`OpenCodeClient`) inside a database transaction.
- **Impact:** Database connections are held during external API calls, leading to connection pool exhaustion and deadlocks.
- **Fix:** Remove `@Transactional` from the main loop. Wrap only the specific database save operations in granular transactions.

### 3. Logic Gaps: Workflow Lifecycle
**Severity:** High
- **Issue:** `WorkflowStateEngine.handleArtisanCompletion()` is empty. Workflows never transition to `COMPLETED`.
- **Impact:** Infinite "Running" state for all workflows.
- **Fix:** Implement logic to check if all tasks in a workflow are complete, then update the Workflow status.

### 4. Resilience: Error Handling & Timeouts
**Severity:** High
- **Issue:** Exceptions during polling or parsing are logged but swallowed. Tasks remain `IN_PROGRESS` forever ("Zombie Tasks"). Regex parsing of artifacts is brittle.
- **Impact:** Silent failures require manual database intervention to fix.
- **Fix:** 
    - Transition tasks to `FAILED` on exception.
    - Add a timeout mechanism (e.g., check `updatedAt` vs current time).
    - Improve Artifact parsing robustness.

### 5. Security: Configuration
**Severity:** Medium
- **Issue:** Hardcoded secrets in `application.yaml`.
- **Fix:** Use environment variable placeholders (e.g., `${DB_PASSWORD}`).

---

## Implementation Plan

I will address these issues in the following order to stabilize the system:

### Step 1: Data Access Optimization
- Update `TaskRepository` to add `findByStatus`.
- Add DB indexes (via JPA annotations).

### Step 2: Refactor Orchestration Loop
- Rewrite `pollTasks` to:
    - Use the new repository method (fetching small batches).
    - Remove the method-level `@Transactional`.
    - Handle exceptions by marking tasks as `FAILED`.

### Step 3: Implement Completion Logic
- Implement `handleArtisanCompletion` in `WorkflowStateEngine`.
- Add logic to verify if all tasks for a workflow are done.

### Step 4: Security & Configuration
- Externalize sensitive configuration in `application.yaml`.

---

## Verification
- Run the existing `OrchestrationServiceTest` (adapted for the changes) to ensure no regression.
- Validate that workflows now reach the `COMPLETED` state.
