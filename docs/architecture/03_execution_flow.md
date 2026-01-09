# Execution Flow (Sequence Diagram)

This document visualizes the dynamic behavior of the system during a standard workflow lifecycle: **"Idea -> Design -> Implementation"**.

## Sequence Diagram

```mermaid
sequenceDiagram
    actor User
    participant API as WorkflowController
    participant Orch as OrchestrationService
    participant DB as Database
    participant OC as OpenCodeClient (Ext)
    participant Engine as WorkflowStateEngine

    %% Phase 1: Initiation
    User->>API: POST /api/workflows ("Build X")
    API->>Orch: startWorkflow("Build X")
    Orch->>DB: Save Workflow + Task(Architect, PENDING)
    Orch-->>API: Return workflowId
    API-->>User: 200 OK (STARTED)

    %% Phase 2: The Loop (Poll 1)
    loop Every 5s (Scheduled)
        Orch->>DB: Find PENDING Tasks
        activate Orch
        DB-->>Orch: [Task(Architect)]
        
        Orch->>OC: createSession(agent="architect")
        OC-->>Orch: sessionId
        Orch->>OC: sendMessage("Build X")
        Orch->>DB: Update Task(IN_PROGRESS, sessionId)
        deactivate Orch
    end

    %% Phase 3: Completion & Handoff (Poll 2)
    loop Every 5s (Scheduled)
        Orch->>DB: Find IN_PROGRESS Tasks
        activate Orch
        DB-->>Orch: [Task(Architect)]
        
        Orch->>OC: getMessages(sessionId)
        OC-->>Orch: [Msg(Assistant, "```yaml...```")]
        
        Note over Orch: Regex detects YAML block
        
        Orch->>DB: Save Artifact(DESIGN_ARCHITECT.yaml)
        Orch->>DB: Update Task(COMPLETED)
        Orch->>Engine: publish(TaskCompletedEvent)
        deactivate Orch
        
        activate Engine
        Engine->>Engine: Parse YAML to DesignSpec
        loop For each Component in Design
            Engine->>DB: Create Task(Artisan, PENDING)
        end
        deactivate Engine
    end

    %% Phase 4: Implementation (Poll 3)
    loop Every 5s (Scheduled)
        Orch->>DB: Find PENDING Tasks
        activate Orch
        DB-->>Orch: [Task(Artisan: UserService), Task(Artisan: AuthService)]
        
        Note over Orch: Dispatch loop repeats for new tasks...
        Orch->>OC: createSession(agent="artisan", context=DesignSpec)
        Orch->>DB: Update Task(IN_PROGRESS)
        deactivate Orch
    end
```

## Detailed Flow Steps

1.  **Initiation:**
    - The user provides a high-level goal.
    - The system persists the initial state. Crucially, it creates the first task for the **Architect** agent but leaves it in `PENDING` state.

2.  **Dispatch (The Manager):**
    - The `OrchestrationService` runs a scheduled job.
    - It picks up the `PENDING` Architect task.
    - It initiates a session with the OpenCode server using the `architect` profile ID.
    - It sends the user's goal as the prompt.
    - The task moves to `IN_PROGRESS`.

3.  **Polling & Detection:**
    - The scheduler polls for updates on `IN_PROGRESS` tasks.
    - It retrieves message history from OpenCode.
    - It applies a heuristic (YAML block detection) to determine if the agent has finished its work.

4.  **State Transition (The Brain):**
    - Once the Architect is done, the `OrchestrationService` captures the output as an **Artifact**.
    - It publishes an event, decoupling the "Manager" from the "Logic".
    - The `WorkflowStateEngine` receives the event. It parses the YAML artifact into a Java object (`DesignSpec`).
    - Based on the components defined in the design (e.g., "UserService", "AuthService"), the Engine creates new `PENDING` tasks for the **Artisan** agent.

5.  **Recursion:**
    - The `OrchestrationService`'s next poll cycle sees these new `PENDING` Artisan tasks and repeats the dispatch process (Phase 2), effectively driving the workflow forward autonomously.
