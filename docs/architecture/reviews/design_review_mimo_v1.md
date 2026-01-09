# Architecture Review: Orchestra System v1

**Date:** January 9, 2026  
**Reviewer:** Distinguished Engineer  
**Status:** Initial Design Review

---

## Executive Summary

Orchestra is a Spring Boot-based control plane for orchestrating autonomous AI agents (via OpenCode) to perform software engineering tasks. The system implements a **delegated autonomy** model where the orchestration layer manages state and workflow progression, while intelligence is outsourced to specialized AI agents.

**Overall Assessment:** The architecture demonstrates solid foundational thinking with clear separation of concerns. However, several critical production-readiness gaps exist around error handling, observability, and scalability.

---

## Architectural Intent

The system follows a **ReAct (Reasoning-Action) pattern** with **Artifact-Driven State Transitions**:

1. **Control Plane (Orchestra):** Manages workflow lifecycle, state persistence, and dispatch logic
2. **Data Plane (OpenCode):** Executes specialized agent personas (Architect, Artisan, etc.)
3. **Event-Driven Loop:** Decouples orchestration mechanics from business logic via Spring Events
4. **Artifact-Driven:** Workflow progression is triggered by structured outputs (YAML specs) rather than hardcoded steps

---

## Strengths

### 1. **Clean Separation of Concerns**
- **OrchestrationService** acts as the "Manager" - handles polling, dispatch, and completion detection
- **WorkflowStateEngine** acts as the "Brain" - contains business logic for state transitions
- **OpenCodeClient** provides a clean abstraction over the external AI service

### 2. **Event-Driven Architecture**
- `TaskCompletedEvent` decouples the mechanical process (polling/dispatch) from business logic (state transitions)
- Enables easy extension of workflow logic without modifying the orchestration loop

### 3. **Strong Typing for AI Outputs**
- `DesignSpec` Java records provide compile-time safety for parsing Architect's YAML output
- Prevents runtime errors from malformed AI responses

### 4. **Testability**
- `MockOpenCodeClient` enables integration testing without external dependencies
- Test profile uses H2 in-memory database for fast, isolated tests

### 5. **Database-Backed State**
- All workflow state is persisted, enabling recovery from restarts
- Audit trails via `created_at`/`updated_at` timestamps

---

## Critical Concerns

### 1. **Error Handling & Resilience** ⚠️ **HIGH PRIORITY**

**Issues:**
- `pollTasks()` catches exceptions but only logs them - tasks remain in `IN_PROGRESS` state indefinitely
- No retry logic for failed tasks
- No circuit breaker pattern for OpenCode service failures
- `WorkflowStateEngine` silently swallows YAML parsing failures

**Impact:** System can hang workflows without visibility or recovery.

**Recommendations:**
```java
// Add task retry counters and max retry limits
// Implement circuit breaker for OpenCodeClient
// Add dead-letter queue for permanently failed tasks
// Publish TaskFailedEvent for monitoring
```

### 2. **Polling Architecture Scalability** ⚠️ **HIGH PRIORITY**

**Issues:**
- `@Scheduled(fixedDelay = 5000)` runs globally - all workflows share the same poller
- `taskRepository.findAll()` loads ALL tasks into memory
- No backpressure mechanism - high task volume = high database load
- Linear scan of tasks is O(n) where n = total tasks in system

**Impact:** Won't scale beyond a handful of concurrent workflows.

**Recommendations:**
```java
// Use batched queries with LIMIT and status-based indexing
// Implement per-workflow or per-task polling intervals
// Consider message queue (SQS/RabbitMQ) for task dispatch
// Add pagination to repository queries
```

### 3. **Completion Detection Heuristic** ⚠️ **MEDIUM PRIORITY**

**Issues:**
- `YAML_BLOCK_PATTERN` assumes agent always outputs exactly one YAML block
- No validation that YAML is complete/correct before marking task complete
- No timeout mechanism for tasks that never produce YAML
- Relies on regex which is brittle

**Impact:** False positives (incomplete YAML) or false negatives (tasks stuck forever).

**Recommendations:**
```java
// Add explicit "done" signal from agents
// Implement task timeout (e.g., 30 min max)
// Validate YAML structure before completion
// Support multiple artifact types beyond YAML
```

### 4. **Workflow Completion Logic** ⚠️ **HIGH PRIORITY**

**Issues:**
- `handleArtisanCompletion()` is empty - no workflow resolution logic
- `Workflow.Status` never transitions to `COMPLETED`
- No mechanism to detect when all tasks in a workflow are done

**Impact:** Workflows remain in `RUNNING` state indefinitely.

**Recommendations:**
```java
// Implement completion check in handleArtisanCompletion
// Transition Workflow to COMPLETED when all tasks done
// Add workflow-level error handling (fail-fast if critical task fails)
```

### 5. **Transaction Boundaries** ⚠️ **MEDIUM PRIORITY**

**Issues:**
- `pollTasks()` is `@Transactional` but contains external API calls
- Long-running transaction during polling loop
- Potential for connection pool exhaustion

**Impact:** Database locks held during network I/O.

**Recommendations:**
```java
// Break into smaller transactions
// Use @Transactional(propagation = REQUIRES_NEW) for external calls
// Move API calls outside transaction boundaries
```

### 6. **Observability Gaps** ⚠️ **HIGH PRIORITY**

**Issues:**
- No metrics (task throughput, success rates, latency)
- No distributed tracing across workflow lifecycle
- Structured logging is minimal
- No health checks for OpenCode connectivity

**Impact:** Blind to system health in production.

**Recommendations:**
```java
// Add Micrometer metrics for task states, durations
// Instrument with OpenTelemetry spans
// Add workflow-level correlation IDs
// Expose health endpoint for OpenCode connectivity
```

---

## Design Flaws & Anti-Patterns

### 1. **Agent Repository Anti-Pattern**
```java
// In OrchestrationService.startWorkflow():
Agent architect = agentRepository.findByName("architect")
    .orElseGet(() -> agentRepository.save(Agent.builder()...));
```
**Problem:** Hardcoded agent names scattered in business logic. If agent config changes, code breaks.

**Fix:** Centralize agent configuration in properties or enum.

### 2. **No Idempotency**
- `pollTasks()` can dispatch the same task multiple times if it's slow to transition to `IN_PROGRESS`
- No deduplication of task creation

### 3. **Tight Coupling to OpenCode Response Format**
- Regex pattern `YAML_BLOCK_PATTERN` is brittle
- Assumes specific message structure

### 4. **No Versioning for Artifacts**
- `DesignSpec` is strongly typed but no protocol version negotiation
- Breaking changes in agent output will break the system

---

## Security Considerations

### 1. **Input Validation**
- ✅ `StartWorkflowRequest` has `@Valid`
- ❌ No validation on `goal` length/content
- ❌ No sanitization of artifact content before storage

### 2. **Secrets Management**
- ❌ Database credentials in `application.yaml` (should use environment variables or vault)
- ❌ No mention of how OpenCode API keys are handled

### 3. **API Security**
- ❌ No authentication/authorization on endpoints
- ❌ No rate limiting on workflow creation

---

## Performance Considerations

### Current Bottlenecks
1. **Database:** `findAll()` queries will degrade with task volume
2. **Memory:** Loading all tasks into memory for filtering
3. **CPU:** Regex matching on every message for every active task
4. **Network:** Synchronous HTTP calls during polling

### Scalability Limits
- **Estimated capacity:** ~10-20 concurrent workflows before database becomes bottleneck
- **No horizontal scaling:** Polling loop is single-instance
- **No sharding:** All workflows share same database

---

## Recommendations (Prioritized)

### Phase 1: Production Readiness (Critical)
1. ✅ **Implement task timeout and retry logic**
2. ✅ **Add workflow completion detection**
3. ✅ **Fix transaction boundaries**
4. ✅ **Add comprehensive observability (metrics, tracing, logging)**
5. ✅ **Implement proper error handling with dead-letter queue**

### Phase 2: Scalability (High)
6. ✅ **Replace `findAll()` with batched, indexed queries**
7. ✅ **Add pagination and backpressure**
8. ✅ **Consider message queue for task dispatch**
9. ✅ **Add circuit breaker for OpenCode service**

### Phase 3: Robustness (Medium)
10. ✅ **Add input validation and sanitization**
11. ✅ **Implement API authentication**
12. ✅ **Add artifact versioning**
13. ✅ **Support multiple artifact types**
14. ✅ **Add health check endpoints**

### Phase 4: Advanced Features (Low)
15. ✅ **Workflow cancellation support**
16. ✅ **Task prioritization**
17. ✅ **Parallel task execution within workflow**
18. ✅ **Workflow templates/reusable patterns**
19. ✅ **Human-in-the-loop approval gates**

---

## Alternative Architectures Considered

### Option A: Message Queue-Based (Recommended for Scale)
```
User → API → SQS → Worker → OpenCode → SQS → State Engine
```
**Pros:** Better scalability, fault tolerance, observability
**Cons:** More infrastructure complexity

### Option B: Event Sourcing with CQRS
```
Commands → Event Store → Read Models → Projections
```
**Pros:** Complete audit trail, replay capability, temporal queries
**Cons:** Overkill for current requirements, steeper learning curve

### Option C: Temporal.io / Camunda
**Pros:** Mature workflow engine, built-in retries, observability
**Cons:** External dependency, less control over orchestration logic

---

## Conclusion

Orchestra v1 establishes a **solid conceptual foundation** for AI agent orchestration. The separation between orchestration mechanics and business logic is well-designed, and the artifact-driven state machine pattern is elegant.

However, the current implementation is **prototype-grade, not production-ready**. The critical gaps in error handling, scalability, and observability must be addressed before deployment to production.

**Recommendation:** Proceed with Phase 1 improvements immediately. Consider Phase 2 architecture changes if expecting >20 concurrent workflows. The core design is sound but needs production-hardening.

---

## Files Requiring Immediate Attention

1. `OrchestrationService.java:91-109` - Replace polling loop with batched queries
2. `OrchestrationService.java:127-144` - Add timeout and retry logic
3. `WorkflowStateEngine.java:87-90` - Implement workflow completion logic
4. `OrchestrationService.java:120-124` - Add task failure handling
5. All files - Add comprehensive logging and metrics

---

**Rating:** 6.5/10  
**Verdict:** Promising architecture, requires significant production-hardening before deployment.
