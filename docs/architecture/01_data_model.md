# Data Model (ERD)

This document describes the persistent data model for the Orchestra system. The system uses a relational database (PostgreSQL in production, H2 in dev) to manage the state of autonomous agents, workflows, and the artifacts they produce.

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
        Enum status "PENDING, RUNNING, COMPLETED, FAILED"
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
        Enum status "PENDING, IN_PROGRESS, COMPLETED, FAILED"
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

### 1. Workflow
The root aggregate root representing a user's goal.
- **Lifecycle:** Starts as `RUNNING` when a user submits a request. transitions to `COMPLETED` when all derived tasks are finished.
- **Goal:** Stores the original prompt provided by the user (e.g., "Build a CLI to resize images").

### 2. Agent
Represents a "Worker Profile" available to the system.
- **Abstraction:** This is a metadata wrapper. The actual intelligence logic resides in the OpenCode configuration (`~/.config/opencode/agent/*.md`).
- **Opencode ID:** The critical link that tells the `OpenCodeClient` which persona to invoke (e.g., `architect`, `artisan`).

### 3. Task
A unit of work assigned to a specific Agent within a Workflow.
- **State Machine:**
    - `PENDING`: Created by the Orchestrator/StateEngine, waiting for dispatch.
    - `IN_PROGRESS`: Successfully dispatched to OpenCode; system is polling for results.
    - `COMPLETED`: Agent has finished and produced a valid artifact.
    - `FAILED`: System encountered an error during dispatch or execution.
- **External Session:** Links the Spring entity to the specific chat session in the OpenCode server.
- **Indexes:**
    - `idx_task_status`: Optimized for high-frequency polling of `PENDING` and `IN_PROGRESS` tasks.
    - `idx_task_workflow`: Optimized for workflow-level completion checks.

### 4. Artifact
The tangible output of a Task.
- **Context:** These are not just logs; they are structured data (YAML/Code) used as inputs for subsequent tasks.
- **Example:** The `Architect` produces a `DESIGN_ARCHITECT.yaml` artifact, which the `WorkflowStateEngine` parses to create tasks for the `Artisan`.