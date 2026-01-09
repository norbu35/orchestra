# System Class Structure

This document outlines the static structure of the Java classes that comprise the Orchestra control plane. It highlights the separation between the Domain Model, the Service Layer (Orchestration), and the Infrastructure Layer (OpenCode Integration).

## Class Diagram

```mermaid
classDiagram
    %% API Layer
    class WorkflowController {
        +start(StartWorkflowRequest) WorkflowResponse
        +getStatus(UUID) WorkflowStatusResponse
    }

    %% Service Layer
    class OrchestrationService {
        -pollTasks()
        -dispatchToOpenCode(Task)
        -checkProgress(Task)
        -completeTask(Task, String)
        +startWorkflow(String) UUID
    }

    class WorkflowStateEngine {
        +onTaskCompleted(TaskCompletedEvent)
        -handleOracleCompletion(Task, String)
        -handleArchitectCompletion(Task, String)
        -handleStrategistCompletion(Task, String)
        -handleArtisanCompletion(Task, String)
    }

    class ArtifactStorageService {
        +saveArtifact(Artifact)
    }

    %% Events
    class TaskCompletedEvent {
        +UUID taskId
        +String artifactContent
    }

    %% Infrastructure Layer
    class OpenCodeClient {
        +createSession(path, agentId) Response
        +sendMessage(sessionId, msg) Response
        +getMessages(sessionId) List~Msg~
    }
    
    class MockOpenCodeClient {
        +createSession(path, agentId)
        +sendMessage(sessionId, msg)
    }

    %% Domain Layer (Structured Outputs)
    class ProductSpec {
        <<Record>>
        +ProjectMeta project
        +RequirementsMeta requirements
    }

    class DesignSpec {
        <<Record>>
        +Architecture architecture
        +List~Component~ components
    }

    class ExecutionPlan {
        <<Record>>
        +List~PlanTask~ tasks
        +List~Milestone~ milestones
    }

    class ArtisanResult {
        <<Record>>
        +String status
        +ResultSummary summary
    }

    %% Relationships
    WorkflowController --> OrchestrationService : uses
    OrchestrationService --> OpenCodeClient : delegates execution
    OrchestrationService --> ArtifactStorageService : syncs to disk
    OrchestrationService ..> TaskCompletedEvent : publishes
    WorkflowStateEngine ..> TaskCompletedEvent : listens
    WorkflowStateEngine ..> ProductSpec : parses
    WorkflowStateEngine ..> DesignSpec : parses
    WorkflowStateEngine ..> ExecutionPlan : parses
    WorkflowStateEngine ..> ArtisanResult : parses
    OpenCodeClient <|-- MockOpenCodeClient : extends
```

## Component Overview

### API Layer
- **WorkflowController:** The entry point for external users. Accepts HTTP requests to start workflows and query status. Delegates logic to `OrchestrationService`.

### Service Layer
- **OrchestrationService:** The "Manager". Responsible for:
  - **Lifecycle:** Creating the initial Workflow and Oracle task.
  - **ReAct Loop:** Polling active tasks via optimized `findByStatus` queries.
  - **Dispatch:** Sending tasks to OpenCode via `OpenCodeClient`.
  - **Persistence:** Saving artifacts to DB and Filesystem via `ArtifactStorageService`.
- **WorkflowStateEngine:** The "Brain". Responsible for business logic transitions:
  - Listens for `TaskCompletedEvent`.
  - **Parses Artifacts:** Converts YAML strings into strong types (`ProductSpec`, `DesignSpec`, `ExecutionPlan`).
  - **Next Best Action:** Decides which agent to spawn next (e.g., Architect after Oracle, Strategist after Architect).
  - **Completion Check:** Verifies if all tasks in a workflow are finished.
- **ArtifactStorageService:** Syncs database artifacts to the local filesystem (`.orchestra/artifacts/`), ensuring that agents running in the OpenCode environment can access the context created by previous agents.

### Infrastructure Layer
- **OpenCodeClient:** A `RestClient` wrapper for the OpenCode HTTP API. Handles retry logic (`@Retryable`) for network resilience.
- **MockOpenCodeClient:** Simulates the full multi-agent conversation flow (Oracle -> Architect -> Strategist -> Artisan) for integration testing without a running LLM.

### Domain Structures (Records)
- **ProductSpec:** Matches `SPEC_ORACLE.yaml`. Captures functional requirements and scope.
- **DesignSpec:** Matches `DESIGN_ARCHITECT.yaml`. Captures system architecture and components.
- **ExecutionPlan:** Matches `PLAN_STRATEGIST.yaml`. Captures the dependency-aware list of tasks.
- **ArtisanResult:** Matches `RESULT_ARTISAN.yaml`. Captures the success/failure status of implementation tasks.
