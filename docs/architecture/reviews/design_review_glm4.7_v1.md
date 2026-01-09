# Architecture Review: Orchestra System v1

**Date:** January 9, 2026  
**Reviewer:** Distinguished Engineer  
**Status:** Initial Design Review

---

## Executive Summary

Orchestra demonstrates **solid conceptual foundations** with clear domain modeling and event-driven design. However, the system suffers from **fundamental architectural flaws** that prevent it from scaling beyond prototype-level workloads. The implementation is **not production-ready**.

**Rating: 5/10** - Promising concept, severe implementation gaps.

---

## Architecture Strengths

### 1. Clean Separation of Concerns
- `OrchestrationService` vs `WorkflowStateEngine` separation is elegant
- Event-driven decoupling via Spring Events is well-executed
- Domain models with proper lifecycle management

### 2. Strong Typing for AI Outputs
- `DesignSpec` records provide compile-time safety (DesignSpec.java:10-70)
- Prevents runtime errors from malformed AI responses
- Smart pattern for integrating LLM outputs into typed systems

### 3. Testability Infrastructure
- `MockOpenCodeClient` enables isolated testing
- H2 in-memory database for fast tests
- Clean repository abstractions

---

## Critical Design Flaws

### 1. Polling Architecture is Fundamentally Broken ⚠️

```java
// OrchestrationService.java:95-97 - Scans ENTIRE database every 5 seconds
List<Task> pendingTasks = taskRepository.findAll().stream()
    .filter(t -> t.getStatus() == Task.Status.PENDING)
    .toList();
```

**Problems:**
- O(n) scan where n = total tasks in system
- No indexing utilized (`status` column should be indexed)
- Memory load grows linearly with task count
- No backpressure mechanism

**Impact:** System collapses at ~100-200 concurrent workflows.

**Fix:** Add `findByStatus()` with pagination and database indexes.

---

### 2. Transaction Boundary Disaster ⚠️

```java
// OrchestrationService.java:92 - Transaction spans polling + network I/O
@Scheduled(fixedDelay = 5000)
@Transactional
public void pollTasks() {
    // Database operations
    // Network calls to OpenCodeClient
    openCodeClient.sendMessage(...);  // Blocks transaction!
}
```

**Problems:**
- Database connections held during network latency (seconds)
- Connection pool exhaustion under load
- Locks held while waiting for OpenCode API

**Impact:** Deadlocks, connection pool exhaustion, cascading failures.

**Fix:** Break into smaller transactions, move API calls outside `@Transactional`.

---

### 3. Missing Workflow Completion Logic ⚠️

```java
// WorkflowStateEngine.java:87-90 - Empty implementation
private void handleArtisanCompletion(Task task) {
    log.info("Artisan task {} completed. Checking for workflow resolution.", task.getId());
    // Logic to check if all tasks in workflow are done
}
```

**Problem:** Workflows never transition to `COMPLETED` - they hang in `RUNNING` forever.

**Fix:** Add completion check that transitions `Workflow.Status` when all tasks are `COMPLETED`.

---

### 4. Brittle Completion Detection ⚠️

```java
// OrchestrationService.java:52 - Assumes single YAML block
private static final Pattern YAML_BLOCK_PATTERN = Pattern.compile("```yaml\\s*([\\s\\S]*?)\\s*```");
```

**Problems:**
- No validation that YAML is complete/correct
- False positives from code blocks in conversation
- No timeout for stuck tasks
- Regex is fragile against minor format changes

**Fix:** Add explicit "done" signal, validate YAML structure, implement task timeouts.

---

### 5. Silent Failure Cascades ⚠️

```java
// OrchestrationService.java:141-143 - Swallows errors
} catch (Exception e) {
    log.error("Error polling task {}", task.getId(), e);
}
// Task stays IN_PROGRESS forever

// WorkflowStateEngine.java:82-84 - Swallows YAML errors
} catch (Exception e) {
    log.error("Failed to parse Architect artifact for task {}", task.getId(), e);
}
// No recovery, no retry, no alerting
```

**Impact:** Tasks fail silently with no recovery mechanism.

**Fix:** Add `Task.Status.FAILED` transitions, publish `TaskFailedEvent`, implement retry logic.

---

## Security Vulnerabilities

### 1. Secrets in Plain Text (application.yaml:4-7)
```yaml
datasource:
  password: secret
```
**Fix:** Use environment variables or Vault.

### 2. No API Authentication
- `WorkflowController` has no security layer
- Anyone can spawn workflows
- No rate limiting

**Fix:** Add Spring Security with JWT or OAuth2.

### 3. No Input Validation
- `goal` field has no length/character restrictions
- Artifact content stored unsanitized (SQL injection risk on retrieval)

**Fix:** Add `@Size` constraints, sanitize inputs.

---

## Scalability Analysis

### Current Architecture Limits

| Metric | Estimate | Bottleneck |
|--------|----------|------------|
| Concurrent Workflows | ~10-20 | Database polling |
| Tasks per Workflow | Limited | Memory load from `findAll()` |
| Polling Latency | 5s fixed | Network I/O + DB scan |
| Horizontal Scaling | ❌ No | Single-instance scheduler |

### Why It Won't Scale
1. Polling loop is single-instance (no leader election)
2. `findAll()` loads all tasks into memory
3. No message queue for async processing
4. Synchronous HTTP calls in critical path

### Recommended Pivot
```
Current: API → DB → Poll Loop → OpenCode
Better:   API → SQS → Worker Pool → OpenCode → SQS → State Engine
```

---

## Code Quality Issues

### 1. Hardcoded Magic Strings
```java
// OrchestrationService.java:67, 89 - Agent names scattered
Agent architect = agentRepository.findByName("architect")
```
**Fix:** Create `AgentType` enum.

### 2. Code Duplication
- Agent creation logic duplicated in `startWorkflow()` and `handleArchitectCompletion()`
- Task building pattern repeated 3+ times

### 3. Inconsistent Naming
- `WorkflowStateEngine` vs `OrchestrationService` - unclear ownership
- `inputContext` vs `goal` - similar concepts, different names

### 4. Missing Null Checks
```java
// WorkflowController.java:34 - No null safety
.orElseThrow(() -> new RuntimeException("Workflow not found"));
```
**Fix:** Return `404 Not Found` response.

---

## Observability Gaps ❌

**Missing:**
- Task throughput metrics
- Workflow duration tracking
- Success/failure rates by agent type
- Distributed tracing (OpenTelemetry configured but unused)
- Health checks for OpenCode connectivity

**Impact:** Blind to production issues until users complain.

---

## Positive Patterns Worth Preserving

1. **Event-Driven State Transitions** - Decoupling mechanics from logic is elegant
2. **Strong-Typed Artifacts** - `DesignSpec` records are excellent
3. **Repository Pattern** - Clean data access abstraction
4. **Mock Infrastructure** - Enables rapid development

---

## Recommendations (Prioritized)

### Phase 1: Production Hardening (Critical)
1. Replace `findAll()` with `findByStatus()` + pagination
2. Add database indexes on `tasks(status)`, `tasks(workflow_id)`
3. Fix transaction boundaries - remove `@Transactional` from `pollTasks()`
4. Implement workflow completion in `handleArtisanCompletion()`
5. Add task timeouts (30 min max)
6. Move secrets to environment variables
7. Add API authentication with Spring Security

### Phase 2: Reliability (High)
8. Implement retry logic for failed tasks
9. Add circuit breaker for OpenCodeClient
10. Publish `TaskFailedEvent` with alerting
11. Validate YAML before task completion
12. Add Micrometer metrics for task states/durations
13. Implement proper logging (structured, correlation IDs)

### Phase 3: Scalability (High)
14. Replace polling with message queue (SQS/RabbitMQ)
15. Implement leader election for multi-instance deployment
16. Add per-workflow task prioritization
17. Consider sharding for high-volume deployments

### Phase 4: Robustness (Medium)
18. Add workflow cancellation support
19. Parallel task execution within workflows
20. Human-in-the-loop approval gates
21. Artifact versioning with protocol negotiation

---

## Verdict

**Strengths:** Clean architecture, strong typing, event-driven design

**Weaknesses:** Fundamentally unscalable polling, broken transaction boundaries, missing error handling, security gaps

**Recommendation:** Do not deploy to production. The core concept is sound, but requires significant refactoring to address critical production-readiness gaps. Start with Phase 1 improvements immediately.

**Estimated effort to production-ready:** 4-6 weeks for core fixes, 2-3 months for full scalability pivot.

---

## Files Requiring Immediate Attention

1. `OrchestrationService.java:91-109` - Replace polling loop with batched queries
2. `OrchestrationService.java:127-144` - Add timeout and retry logic
3. `WorkflowStateEngine.java:87-90` - Implement workflow completion logic
4. `OrchestrationService.java:120-124` - Add task failure handling
5. `application.yaml:4-7` - Remove hardcoded credentials
6. `WorkflowController.java:34` - Add proper HTTP error responses
