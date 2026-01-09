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
        -handleArchitectCompletion(Task, String)
        -handleArtisanCompletion(Task)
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

    %% Domain Layer
    class DesignSpec {
        <<Record>>
        +Architecture architecture
        +List~Component~ components
    }

    %% Relationships
    WorkflowController --> OrchestrationService : uses
    OrchestrationService --> OpenCodeClient : delegates execution
    OrchestrationService ..> TaskCompletedEvent : publishes
    WorkflowStateEngine ..> TaskCompletedEvent : listens
    WorkflowStateEngine ..> DesignSpec : parses YAML into
    OpenCodeClient <|-- MockOpenCodeClient : extends
```

## Component Overview

### API Layer
- **WorkflowController:** The entry point for external users. It accepts HTTP requests to start workflows and query their status. It delegates all business logic to the `OrchestrationService`.

### Service Layer
- **OrchestrationService:** The "Manager". It is responsible for:
  - Creating the initial Workflow structure.
  - The "ReAct Loop": Polling active tasks via optimized `findByStatus` queries. It dispatches pending tasks and detects completion.
  - **Transaction Management:** Uses granular transactions per task to avoid blocking database connections during network calls.
  - Interacting with the `OpenCodeClient` to drive the external agents.
- **WorkflowStateEngine:** The "Brain". It contains the business logic for state transitions.
  - It listens for `TaskCompletedEvent`.
  - It parses artifacts (e.g., `DESIGN_ARCHITECT.yaml`) to spawn next-step tasks.
  - It checks for **Workflow Completion** by verifying if all tasks in a workflow are finished.

### Infrastructure Layer
- **OpenCodeClient:** A `RestClient` wrapper that talks to the OpenCode HTTP API. It handles retry logic (`@Retryable`) for network resilience.
- **MockOpenCodeClient:** A specialized implementation active only in the `dev` profile. It simulates the behavior of the AI agents, allowing for rapid integration testing without a running LLM server.

### Domain Structures
- **DesignSpec:** A set of Java Records that strongly type the output from the Architect agent. This allows the Java backend to programmatically understand the software design produced by the LLM.