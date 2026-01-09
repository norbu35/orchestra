# Execution Flow (Sequence Diagram)

This document visualizes the dynamic behavior of the system during the full multi-agent workflow lifecycle: **"Requirements -> Design -> Plan -> Implementation"**.

## Sequence Diagram

```mermaid
sequenceDiagram
    actor User
    participant API as WorkflowController
    participant Orch as OrchestrationService
    participant DB as Database
    participant OC as OpenCodeClient (Ext)
    participant Engine as WorkflowStateEngine

    %% Phase 1: Initiation (Oracle)
    User->>API: POST /api/workflows ("Build X")
    API->>Orch: startWorkflow("Build X")
    Orch->>DB: Save Workflow + Task(Oracle, PENDING)
    Orch-->>API: Return workflowId
    API-->>User: 200 OK (STARTED)

    %% Generic Polling Loop (Applies to all phases)
    loop Every 5s (Scheduled)
        Orch->>DB: findByStatus(PENDING)
        activate Orch
        DB-->>Orch: [Pending Tasks]
        Orch->>OC: createSession(agentId)
        Orch->>OC: sendMessage(context)
        Orch->>DB: Update Task(IN_PROGRESS)
        deactivate Orch

        Orch->>DB: findByStatus(IN_PROGRESS)
        activate Orch
        DB-->>Orch: [Active Tasks]
        Orch->>OC: getMessages(sessionId)
        OC-->>Orch: [Msg(Assistant, "```yaml...```")]
        
        opt If YAML Artifact Found
            Orch->>DB: Save Artifact(YAML)
            Orch->>DB: Update Task(COMPLETED)
            Orch->>Engine: publish(TaskCompletedEvent)
        end
        deactivate Orch
    end

    %% Phase 2: Architecture (Triggered by Oracle Completion)
    rect rgb(240, 248, 255)
        Note over Engine: Event: Oracle Completed
        Engine->>Engine: Parse SPEC_ORACLE.yaml
        Engine->>DB: Create Task(Architect, PENDING)
        Note right of Engine: Context: Product Spec
    end

    %% Phase 3: Planning (Triggered by Architect Completion)
    rect rgb(255, 240, 245)
        Note over Engine: Event: Architect Completed
        Engine->>Engine: Parse DESIGN_ARCHITECT.yaml
        Engine->>DB: Create Task(Strategist, PENDING)
        Note right of Engine: Context: System Design
    end

    %% Phase 4: Implementation (Triggered by Strategist Completion)
    rect rgb(240, 255, 240)
        Note over Engine: Event: Strategist Completed
        Engine->>Engine: Parse PLAN_STRATEGIST.yaml
        loop For each Task in Plan
            Engine->>DB: Create Task(Artisan, PENDING)
            Note right of Engine: Context: Specific Task + Criteria
        end
    end

    %% Phase 5: Workflow Completion
    rect rgb(255, 250, 240)
        Note over Engine: Event: Artisan Completed
        Engine->>DB: findByWorkflowId(workflowId)
        Engine->>Engine: Check if ALL tasks COMPLETED
        alt All Done
            Engine->>DB: Update Workflow(COMPLETED)
        end
    end
```

## Detailed Flow Steps

### 1. Initiation (Requirements Phase)
- **Goal:** Transform vague user intent into concrete functional requirements.
- **Agent:** `Oracle`
- **Input:** User prompt (e.g., "Build a CLI to resize images").
- **Output:** `SPEC_ORACLE.yaml` containing scope, boundaries, and functional requirements.
- **Mechanism:** The system initializes the workflow with a single `PENDING` task for the Oracle agent.

### 2. Architecture Phase
- **Goal:** Design the technical system based on requirements.
- **Trigger:** Completion of the Oracle task.
- **Agent:** `Architect`
- **Input:** `SPEC_ORACLE.yaml`.
- **Output:** `DESIGN_ARCHITECT.yaml` containing components, data models, and API definitions.
- **Mechanism:** `WorkflowStateEngine` parses the Product Spec and creates a new task for the Architect.

### 3. Planning Phase
- **Goal:** Break down the architecture into atomic, implementable steps.
- **Trigger:** Completion of the Architect task.
- **Agent:** `Strategist`
- **Input:** `DESIGN_ARCHITECT.yaml`.
- **Output:** `PLAN_STRATEGIST.yaml` containing a dependency-aware list of tasks (e.g., "T001: Setup Repo", "T002: Create User Entity").
- **Mechanism:** `WorkflowStateEngine` parses the Design Spec and creates a new task for the Strategist.

### 4. Implementation Phase (The Swarm)
- **Goal:** Write code to satisfy the plan.
- **Trigger:** Completion of the Strategist task.
- **Agent:** `Artisan` (Multiple Instances)
- **Input:** Specific task details from the Plan, plus references to the Design.
- **Output:** Code artifacts (and verification logs).
- **Mechanism:** `WorkflowStateEngine` parses the Execution Plan and spawns **N** parallel `PENDING` tasks for the Artisan agent. The `OrchestrationService` picks these up and dispatches them to OpenCode sessions independently.

### 5. Completion
- **Goal:** Finalize the workflow.
- **Trigger:** Completion of *any* Artisan task.
- **Mechanism:** The system checks if all tasks associated with the current workflow are in the `COMPLETED` state. If so, the root `Workflow` entity is updated to `COMPLETED`.
