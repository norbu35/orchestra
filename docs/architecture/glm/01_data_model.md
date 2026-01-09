# Data Model (GLM Architecture Analysis)

This document provides a comprehensive analysis of the data model used in the Orchestra system, based on a thorough review of the source code.

## Overview

The Orchestra system implements a multi-agent orchestration platform where autonomous AI agents collaborate to achieve complex software development tasks. The data model is designed around four core entities that represent the workflow lifecycle: **Workflow**, **Agent**, **Task**, and **Artifact**.

## Entity Relationship Diagram

```mermaid
erDiagram
    WORKFLOW ||--|{ TASK : contains
    AGENT ||--o{ TASK : performs
    TASK ||--o{ ARTIFACT : produces

    WORKFLOW {
        UUID id PK
        String title
        String goal "The high-level user request"
        Enum status "PENDING, RUNNING, COMPLETED, FAILED, CANCELLED"
        Instant created_at
        Instant updated_at
    }

    AGENT {
        UUID id PK
        String name "e.g., 'architect', 'artisan'"
        String description
        String opencode_id "Maps to OpenCode config ID"
        String system_prompt_path "Path to .md definition"
        Instant created_at
        Instant updated_at
    }

    TASK {
        UUID id PK
        UUID workflow_id FK
        UUID assigned_agent_id FK
        String title
        String input_context "The prompt/instruction"
        Enum status "PENDING, ASSIGNED, IN_PROGRESS, COMPLETED, FAILED"
        String external_session_id "OpenCode Session ID"
        Instant created_at
        Instant updated_at
    }

    ARTIFACT {
        UUID id PK
        UUID task_id FK
        String name "e.g., 'DESIGN_ARCHITECT.yaml'"
        String type "MIME type (application/yaml)"
        Text content "The raw output content"
        String file_path "Relative project path"
        Instant created_at
    }
```

## Entity Descriptions

### 1. Workflow (Aggregate Root)

**Location:** `src/main/java/dev/norbu/orchestra/domain/model/Workflow.java`

The root entity representing a complete software development initiative or goal.

**Attributes:**
- `id` (UUID, PK): Unique identifier for the workflow
- `title` (String): Human-readable title (truncated from goal if >20 chars)
- `goal` (String, TEXT): The original high-level user request (e.g., "Build a CLI to resize images")
- `status` (Enum): Current state of the workflow
  - `PENDING`: Initial state
  - `RUNNING`: Active execution
  - `COMPLETED`: All tasks finished successfully
  - `FAILED`: Workflow encountered unrecoverable error
  - `CANCELLED`: User or system cancelled the workflow
- `createdAt` (Instant): Timestamp when workflow was created
- `updatedAt` (Instant): Last modification timestamp

**Relationships:**
- One-to-Many with Task: A workflow contains multiple tasks
- Uses JPA cascade operations: All tasks are persisted/removed with the workflow

**Lifecycle:**
1. Created in `RUNNING` state by `OrchestrationService.startWorkflow()`
2. Transition to `COMPLETED` when all descendant tasks finish (`WorkflowStateEngine`)
3. Audit fields automatically managed by `@EntityListeners(AuditingEntityListener.class)`

### 2. Agent (Worker Profile)

**Location:** `src/main/java/dev/norbu/orchestra/domain/model/Agent.java`

Represents a type of autonomous worker available in the system. This is metadata that maps to OpenCode agent configurations.

**Attributes:**
- `id` (UUID, PK): Unique identifier for the agent
- `name` (String, unique): Agent identifier (e.g., "architect", "artisan")
- `description` (String): Human-readable description of the agent's role
- `opencodeId` (String): The ID used to invoke this agent in the OpenCode system
- `systemPromptPath` (String): File path to the agent's system prompt (e.g., `~/.config/opencode/agent/architect.md`)
- `createdAt` (Instant): Creation timestamp
- `updatedAt` (Instant): Last modification timestamp

**Design Intent:**
- Serves as a registry of available worker types
- Decouples the orchestrator from OpenCode implementation details
- Allows dynamic addition of new agent types without code changes
- The actual intelligence resides in external OpenCode configuration files

**Pre-configured Agents:**
- **Architect**: Responsible for high-level design and architecture (creates `DESIGN_ARCHITECT.yaml`)
- **Artisan**: Responsible for implementation of specific components

### 3. Task (Unit of Work)

**Location:** `src/main/java/dev/norbu/orchestra/domain/model/Task.java`

Represents a discrete unit of work assigned to a specific agent within a workflow.

**Attributes:**
- `id` (UUID, PK): Unique identifier for the task
- `workflow` (ManyToOne FK): Parent workflow this task belongs to
- `assignedAgent` (ManyToOne FK, EAGER): The agent assigned to execute this task
- `title` (String): Human-readable task description
- `inputContext` (String, TEXT): The prompt or instruction sent to the agent
- `status` (Enum): Current state of task execution
  - `PENDING`: Created, waiting to be dispatched
  - `ASSIGNED`: Reserved but not yet started (currently unused in flow)
  - `IN_PROGRESS`: Dispatched to OpenCode, actively executing
  - `COMPLETED`: Successfully finished with valid artifact
  - `FAILED`: Encountered error during execution
- `externalSessionId` (String): Links to the specific OpenCode chat session
- `createdAt` (Instant): Creation timestamp
- `updatedAt` (Instant): Last modification timestamp

**Relationships:**
- Many-to-One with Workflow: Each task belongs to exactly one workflow
- Many-to-One with Agent: Each task is assigned to exactly one agent
- One-to-Many with Artifact: Each task can produce multiple artifacts

**Performance Optimizations:**
- **Index on status**: `idx_task_status` optimizes the high-frequency polling queries (`findByStatus`)
- **Index on workflow**: `idx_task_workflow` optimizes workflow completion checks
- Eager loading on Agent: Agent is loaded with task to avoid N+1 query issues during polling

**State Machine:**

```mermaid
stateDiagram-v2
    [*] --> PENDING: Task created
    PENDING --> IN_PROGRESS: Dispatched to OpenCode
    IN_PROGRESS --> COMPLETED: YAML artifact detected
    IN_PROGRESS --> FAILED: Error during polling
    PENDING --> FAILED: Dispatch error
    COMPLETED --> [*]
    FAILED --> [*]
```

### 4. Artifact (Output)

**Location:** `src/main/java/dev/norbu/orchestra/domain/model/Artifact.java`

Represents the tangible output produced by an agent during task execution.

**Attributes:**
- `id` (UUID, PK): Unique identifier for the artifact
- `task` (ManyToOne FK): The task that produced this artifact
- `name` (String): Descriptive name (e.g., "DESIGN_ARCHITECT.yaml")
- `type` (String): MIME type indicating content format
- `content` (String, TEXT): The raw content of the artifact
- `filePath` (String): Optional path indicating where the artifact should be stored in the repository
- `createdAt` (Instant): Creation timestamp

**Design Patterns:**
- Serves as the communication mechanism between agents
- Artifacts are consumed by `WorkflowStateEngine` to determine next steps
- Example flow: Architect produces YAML → StateEngine parses → Creates Artisan tasks
- Enables traceability of all outputs produced during workflow execution

**Artifact Types:**
1. **YAML Specifications**: Structured design documents (e.g., `DESIGN_ARCHITECT.yaml`)
2. **Code Snippets**: Implementation code produced by artisans
3. **Documentation**: Markdown files, comments, or explanatory text
4. **Test Cases**: Automated tests generated during development

## Database Schema

### PostgreSQL Implementation (Production)

**Connection:** Configured in `application.yaml`
```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/mydatabase
    driver-class-name: org.postgresql.Driver
```

**DDL-auto Strategy:** `update` - Hibernate automatically updates schema based on JPA annotations

### H2 Database (Development)

**Configuration:** Available as runtime dependency
**Purpose:** Fast in-memory database for testing and local development

### Table Relationships

**Foreign Keys:**
- `tasks.workflow_id` → `workflows.id` (ON DELETE CASCADE)
- `tasks.assigned_agent_id` → `agents.id`
- `artifacts.task_id` → `tasks.id` (ON DELETE CASCADE)

**Cascade Behavior:**
- Deleting a workflow deletes all its tasks
- Deleting a task deletes all its artifacts
- Prevents orphaned records and maintains referential integrity

## Data Flow Through the Model

### 1. Workflow Initialization
```
User Request → Workflow(RUNNING) + Task(Architect, PENDING)
```

### 2. Architect Execution
```
Task(PENDING) → Task(IN_PROGRESS) → Artifact(YAML) + Task(COMPLETED)
```

### 3. State Engine Processing
```
Artifact(YAML) → DesignSpec Object → Multiple Tasks(Artisan, PENDING)
```

### 4. Artisan Execution
```
Task(PENDING) → Task(IN_PROGRESS) → Artifact(Code) + Task(COMPLETED)
```

### 5. Workflow Completion
```
All Tasks(COMPLETED) → Workflow(COMPLETED)
```

## Audit Trails

**Enabled via:** `@EnableJpaAuditing` in `OrchestraApplication.java`

All entities include automatic timestamp management:
- `@CreatedDate`: Automatically set on entity creation
- `@LastModifiedDate`: Automatically updated on any modification

This provides:
- Complete execution timeline for workflows
- Debugging capability through historical analysis
- Performance metrics (time to complete tasks)

## Design Decisions & Trade-offs

### UUID vs Auto-increment IDs
**Decision:** Use UUID for all primary keys
**Rationale:**
- Distributed system friendly
- No ID collision across environments
- Security through obscurity (hard to guess)
- Supports future horizontal scaling

### Enum for Status Fields
**Decision:** Use JPA EnumType.STRING
**Rationale:**
- Database readable status values
- Easy debugging without decoding
- Schema changes don't break existing data
- Type safety in Java code

### TEXT columns for content
**Decision:** Use TEXT for large fields (goal, inputContext, content)
**Rationale:**
- Supports variable-length content without size constraints
- PostgreSQL TEXT type is efficient
- No need for VARCHAR limits
- Allows complex prompts and outputs

### EAGER loading for Agent
**Decision:** Fetch agent eagerly in Task entity
**Rationale:**
- Agent information is always needed during task processing
- Avoids N+1 query problems in polling loops
- Agent data is small and doesn't change frequently
- Simplifies transaction boundaries

### Indexing Strategy
**Decision:** Index on status and workflow_id in Task table
**Rationale:**
- `findByStatus` is called every 5 seconds (high frequency)
- `findByWorkflowId` is called on every task completion
- Write operations are less frequent than reads
- Significantly improves polling performance

## Future Extensions

The data model is designed to accommodate future enhancements:

1. **Additional Agent Types**: Can add new agents without schema changes
2. **Parallel Task Execution**: Multiple IN_PROGRESS tasks per workflow
3. **Task Dependencies**: Add precedence constraints between tasks
4. **Artifact Versioning**: Track evolution of artifacts
5. **Workflow Templates**: Pre-defined workflows for common patterns
6. **Task Retry Logic**: Track retry attempts and failures
7. **Resource Monitoring**: Add CPU/memory usage tracking per task

## Summary

The Orchestra data model implements a clean separation of concerns:
- **Workflow** defines the overall goal
- **Agent** defines available worker types
- **Task** defines specific units of work
- **Artifact** defines outputs/communications

This structure enables flexible orchestration where agents communicate through artifacts, and the state engine dynamically determines next steps based on task outputs. The model is optimized for the polling-based execution pattern with indexed queries on frequently-accessed fields.
