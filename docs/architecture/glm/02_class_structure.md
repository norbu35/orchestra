# Class Structure (GLM Architecture Analysis)

This document provides a comprehensive analysis of the class structure and architecture of the Orchestra system, based on thorough review of the source code.

## System Architecture Overview

The Orchestra system follows a layered architecture pattern with clear separation of concerns:

```
┌─────────────────────────────────────────────────────┐
│                   API Layer                         │
│           (WorkflowController, DTOs)                 │
├─────────────────────────────────────────────────────┤
│                   Service Layer                     │
│   (OrchestrationService, WorkflowStateEngine)        │
├─────────────────────────────────────────────────────┤
│                   Domain Layer                      │
│    (Models, Repositories, Events, Value Objects)     │
├─────────────────────────────────────────────────────┤
│              Infrastructure Layer                   │
│        (OpenCodeClient, MockOpenCodeClient)         │
└─────────────────────────────────────────────────────┘
```

## Complete Class Diagram

```mermaid
classDiagram
    %% API Layer
    class WorkflowController {
        <<@RestController>>
        +start(StartWorkflowRequest) WorkflowResponse
        +getStatus(UUID) WorkflowStatusResponse
    }

    class StartWorkflowRequest {
        <<@Data>>
        -String goal
    }

    class WorkflowResponse {
        <<@Data>>
        -UUID workflowId
        -String status
    }

    class WorkflowStatusResponse {
        <<@Data>>
        -UUID id
        -String title
        -String status
        -List~TaskSummary~ tasks
    }

    class TaskSummary {
        <<@Data @Builder>>
        -UUID id
        -String agent
        -String title
        -String status
        -List~String~ artifactNames
    }

    %% Service Layer
    class OrchestrationService {
        <<@Service>>
        -WorkflowRepository workflowRepository
        -TaskRepository taskRepository
        -AgentRepository agentRepository
        -ArtifactRepository artifactRepository
        -OpenCodeClient openCodeClient
        -ApplicationEventPublisher eventPublisher
        -Pattern YAML_BLOCK_PATTERN
        +startWorkflow(String goal) UUID
        -pollTasks()
        -dispatchToOpenCode(Task)
        -checkProgress(Task)
        -completeTask(Task, String yamlContent)
    }

    class WorkflowStateEngine {
        <<@Service>>
        -TaskRepository taskRepository
        -AgentRepository agentRepository
        -WorkflowRepository workflowRepository
        -ObjectMapper yamlMapper
        +onTaskCompleted(TaskCompletedEvent)
        -handleArchitectCompletion(Task, String yamlContent)
        -handleArtisanCompletion(Task)
    }

    %% Events
    class TaskCompletedEvent {
        <<Record>>
        +UUID taskId
        +String artifactContent
    }

    %% Infrastructure Layer
    class OpenCodeClient {
        <<@Service>>
        -RestClient restClient
        +createSession(String projectPath, String agentId) OpenCodeSessionResponse
        +sendMessage(String sessionId, String message) OpenCodeMessageResponse
        +getMessages(String sessionId) List~OpenCodeMessageResponse~
    }

    class MockOpenCodeClient {
        <<@Service @Profile("dev")>>
        -Map~String, List~Message~~ sessionMessages
        -AtomicInteger messageCounter
        +createSession(String projectPath, String agentId) OpenCodeSessionResponse
        +sendMessage(String sessionId, String message) OpenCodeMessageResponse
        +getMessages(String sessionId) List~OpenCodeMessageResponse~
    }

    class OpenCodeSessionRequest {
        <<@Data @Builder>>
        -String projectPath
        -String agentId
    }

    class OpenCodeSessionResponse {
        <<@Data>>
        -String sessionId
        -String status
    }

    class OpenCodeMessageRequest {
        <<@Data @Builder>>
        -String content
        -String role
    }

    class OpenCodeMessageResponse {
        <<@Data>>
        -String messageId
        -String content
        -String role
        -boolean isComplete
    }

    %% Domain Layer - Models
    class Workflow {
        <<@Entity>>
        -UUID id
        -String title
        -String goal
        -Status status
        -List~Task~ tasks
        -Instant createdAt
        -Instant updatedAt
        +enum Status
    }

    class Agent {
        <<@Entity>>
        -UUID id
        -String name
        -String description
        -String opencodeId
        -String systemPromptPath
        -Instant createdAt
        -Instant updatedAt
    }

    class Task {
        <<@Entity>>
        -UUID id
        -Workflow workflow
        -Agent assignedAgent
        -String title
        -String inputContext
        -Status status
        -String externalSessionId
        -List~Artifact~ outputArtifacts
        -Instant createdAt
        -Instant updatedAt
        +enum Status
    }

    class Artifact {
        <<@Entity>>
        -UUID id
        -Task task
        -String name
        -String type
        -String content
        -String filePath
        -Instant createdAt
    }

    %% Domain Layer - Repositories
    class WorkflowRepository {
        <<@Repository>>
        +findById(UUID) Optional~Workflow~
    }

    class AgentRepository {
        <<@Repository>>
        +findByName(String name) Optional~Agent~
    }

    class TaskRepository {
        <<@Repository>>
        +findByStatus(Task.Status status) List~Task~
        +findByWorkflowId(UUID workflowId) List~Task~
    }

    class ArtifactRepository {
        <<@Repository>>
        +findById(UUID) Optional~Artifact~
    }

    %% Domain Layer - Value Objects
    class DesignSpec {
        <<Record>>
        +Integer protocolVersion
        +ArtifactMeta artifact
        +InputsMeta inputs
        +Architecture architecture
        +List~ApiSpec~ apis
        +DataModel dataModel
        +List~Subsystem~ subsystems
        +List~RequirementMap~ requirementMapping
        +List~Map~ openQuestions
    }

    class Architecture {
        <<Record>>
        +String overview
        +String projectType
        +List~RepoPath~ repositoryStructure
        +List~Component~ components
    }

    class Component {
        <<Record>>
        +String name
        +String responsibility
        +List~String~ dependencies
    }

    %% Relationships
    WorkflowController --> OrchestrationService : uses
    WorkflowController --> WorkflowRepository : queries
    OrchestrationService --> WorkflowRepository : persists
    OrchestrationService --> TaskRepository : queries/persists
    OrchestrationService --> AgentRepository : queries/persists
    OrchestrationService --> ArtifactRepository : persists
    OrchestrationService --> OpenCodeClient : delegates to
    OrchestrationService ..> TaskCompletedEvent : publishes
    OrchestrationService --> Workflow : creates
    OrchestrationService --> Task : creates/updates

    WorkflowStateEngine --> TaskRepository : queries
    WorkflowStateEngine --> AgentRepository : queries
    WorkflowStateEngine --> WorkflowRepository : updates
    WorkflowStateEngine ..> TaskCompletedEvent : listens to
    WorkflowStateEngine --> DesignSpec : parses YAML into
    WorkflowStateEngine --> Task : creates

    OpenCodeClient <|-- MockOpenCodeClient : extends

    Workflow "1" *-- "many" Task : contains
    Agent "1" o-- "many" Task : performs
    Task "1" *-- "many" Artifact : produces

    TaskRepository ..> Task : manages
    WorkflowRepository ..> Workflow : manages
    AgentRepository ..> Agent : manages
    ArtifactRepository ..> Artifact : manages
```

## Layer-by-Layer Analysis

### 1. API Layer

**Location:** `src/main/java/dev/norbu/orchestra/api/`

**Purpose:** Exposes REST endpoints for external clients to interact with the system.

#### WorkflowController

**Location:** `src/main/java/dev/norbu/orchestra/api/WorkflowController.java`

**Responsibilities:**
- Accept HTTP requests for workflow operations
- Delegate business logic to service layer
- Transform domain models to API DTOs
- Handle validation and error responses

**Key Methods:**

```java
@PostMapping
public ResponseEntity<WorkflowResponse> start(@Valid @RequestBody StartWorkflowRequest request)
```
- Creates a new workflow from user goal
- Validates request using Jakarta Bean Validation
- Returns workflow ID for tracking

```java
@GetMapping("/{id}")
public ResponseEntity<WorkflowStatusResponse> getStatus(@PathVariable UUID id)
```
- Retrieves current status of a workflow
- Returns summary of all tasks and artifacts
- Throws `RuntimeException` if workflow not found (simplified error handling)

**Design Patterns:**
- **DTO Pattern**: Separates API contracts from domain models
- **Controller-Service Separation**: Controller has no business logic

#### DTOs

**StartWorkflowRequest**
- Single field: `goal` (validated with `@NotBlank`)
- Purpose: Encapsulate user input with validation rules

**WorkflowResponse**
- Contains: `workflowId`, `status`
- Purpose: Provide minimal confirmation of workflow initiation

**WorkflowStatusResponse**
- Contains: `id`, `title`, `status`, `tasks`
- Nested `TaskSummary` for each task
- Purpose: Comprehensive workflow status view

---

### 2. Service Layer

**Location:** `src/main/java/dev/norbu/orchestra/service/`

**Purpose:** Contains business logic and orchestration rules.

#### OrchestrationService

**Location:** `src/main/java/dev/norbu/orchestra/service/OrchestrationService.java`

**Role:** The "Manager" - Handles task lifecycle and external communication

**Key Responsibilities:**

1. **Workflow Initialization** (`startWorkflow`)
   - Creates Workflow entity with title and goal
   - Creates initial Task for Architect agent
   - Persists both entities
   - Returns workflow ID

2. **Polling Loop** (`pollTasks`)
   - Runs every 5 seconds (`@Scheduled(fixedDelay = 5000)`)
   - Two-phase polling:
     - Dispatch PENDING tasks
     - Check progress on IN_PROGRESS tasks
   - Error handling: Critical errors are logged but don't stop the loop

3. **Task Dispatch** (`dispatchToOpenCode`)
   - Creates OpenCode session with appropriate agent
   - Sends input context as initial message
   - Updates task to IN_PROGRESS
   - Handles failures by marking task as FAILED

4. **Progress Monitoring** (`checkProgress`)
   - Retrieves message history from OpenCode
   - Scans for YAML blocks using regex pattern
   - Triggers completion when artifact detected

5. **Task Completion** (`completeTask`)
   - Perserves YAML output as Artifact
   - Updates task status to COMPLETED
   - Publishes `TaskCompletedEvent` for decoupled handling

**Design Decisions:**

**Why Non-Transactional Dispatch:**
```java
// No @Transactional here to avoid holding DB connection during API call
private void dispatchToOpenCode(Task task) {
    // Network call happens outside transaction
    // Only save() at end is transactional
}
```
- Prevents long-running transactions during network I/O
- Allows database connections to be released during API calls
- Individual save() operations are still transactional

**Scheduled Polling vs Event-Driven:**
- Polling chosen for simplicity and reliability
- OpenCode API doesn't provide webhooks
- 5-second interval balances responsiveness and load

**Batch Queries:**
```java
List<Task> pendingTasks = taskRepository.findByStatus(Task.Status.PENDING);
```
- Fetches all pending tasks in single query
- Avoids N+1 query problems
- Optimized by database index on status field

**Artifact Detection Pattern:**
```java
private static final Pattern YAML_BLOCK_PATTERN =
    Pattern.compile("```yaml\\s*([\\s\\S]*?)\\s*```");
```
- Simple heuristic for task completion
- Detects structured output (YAML) as completion signal
- Could be extended to support other formats

#### WorkflowStateEngine

**Location:** `src/main/java/dev/norbu/orchestra/service/WorkflowStateEngine.java`

**Role:** The "Brain" - Handles state transitions and task generation

**Key Responsibilities:**

1. **Event Handling** (`onTaskCompleted`)
   - Listens for `TaskCompletedEvent`
   - Routes to appropriate handler based on agent type
   - Transactional to ensure atomic state transitions

2. **Architect Completion Handler** (`handleArchitectCompletion`)
   - Parses YAML artifact into `DesignSpec` object
   - Creates Artisan tasks for each component in design
   - Uses Jackson YAML mapper for deserialization

3. **Artisan Completion Handler** (`handleArtisanCompletion`)
   - Checks if all tasks in workflow are completed
   - If complete, marks workflow as COMPLETED
   - Otherwise, workflow remains RUNNING

**Design Patterns:**

**Event-Driven Architecture:**
```java
@EventListener
@Transactional
public void onTaskCompleted(TaskCompletedEvent event)
```
- Decouples completion handling from completion detection
- Allows multiple listeners (extensibility)
- Enables async processing in future

**Strategy Pattern (Implicit):**
- Different handling for different agent types
- Could be refactored to explicit strategy interface
- Currently implemented with if-else statements

**Design-Specific Logic:**
- Hard-coded handling for "architect" and "artisan"
- Parses specific YAML structure (`DesignSpec`)
- This is the core intelligence of the system

**Error Handling:**
```java
} catch (Exception e) {
    log.error("Failed to parse Architect artifact for task {}", task.getId(), e);
    // Ideally mark task as failed or alert
}
```
- Graceful degradation on parse errors
- Logs error but doesn't fail entire workflow
- Comment suggests future improvement

---

### 3. Domain Layer

**Location:** `src/main/java/dev/norbu/orchestra/domain/`

**Purpose:** Contains business entities, repositories, events, and value objects.

#### Entity Models

All entities follow standard JPA patterns:
- `@Entity` and `@Table` annotations
- Lombok annotations for boilerplate reduction
- `@EntityListeners(AuditingEntityListener.class)` for audit fields
- Builder pattern for object construction

**Status Enums:**
Each entity with state machine includes inner enum:
```java
public enum Status {
    PENDING, RUNNING, COMPLETED, FAILED, CANCELLED
}
```

#### Repository Interfaces

All repositories extend `JpaRepository<UUID>`:
- Basic CRUD operations inherited
- Custom finder methods defined by naming convention

**Custom Finders:**

```java
Optional<Agent> findByName(String name);
```
- Returns agent by unique name
- Used to look up "architect" and "artisan"

```java
List<Task> findByStatus(Task.Status status);
```
- Returns all tasks with given status
- Called every 5 seconds in polling loop
- Optimized by database index

```java
List<Task> findByWorkflowId(UUID workflowId);
```
- Returns all tasks in a workflow
- Used to check workflow completion
- Optimized by database index

#### Events

**TaskCompletedEvent**

**Location:** `src/main/java/dev/norbu/orchestra/event/TaskCompletedEvent.java`

```java
public record TaskCompletedEvent(UUID taskId, String artifactContent) {}
```

**Design Choice:**
- Uses Java Record (immutable data carrier)
- Simple, concise, and thread-safe
- Perfect for event bus use case

**Publishing:**
```java
eventPublisher.publishEvent(new TaskCompletedEvent(task.getId(), yamlContent));
```

**Listening:**
```java
@EventListener
@Transactional
public void onTaskCompleted(TaskCompletedEvent event)
```

#### Value Objects

**DesignSpec and Related Records**

**Location:** `src/main/java/dev/norbu/orchestra/domain/structs/DesignSpec.java`

**Purpose:** Strongly-typed representation of Architect's YAML output

**Structure:**
```java
public record DesignSpec(
    Integer protocolVersion,
    ArtifactMeta artifact,
    InputsMeta inputs,
    Architecture architecture,
    List<ApiSpec> apis,
    DataModel dataModel,
    List<Subsystem> subsystems,
    List<RequirementMap> requirementMapping,
    List<Map<String, Object>> openQuestions
) { ... nested records ... }
```

**Design Decisions:**

**Records over Classes:**
- Immutable by design
- Automatic equals/hashCode/toString
- Perfect for data transfer
- Java 14+ feature

**Nested Records:**
- Hierarchical structure mirrors YAML
- Type-safe navigation (e.g., `spec.architecture().components()`)
- Self-documenting field structure

**Flexible Last Field:**
```java
List<Map<String, Object>> openQuestions
```
- Allows arbitrary question/answer pairs
- Type safety sacrificed for flexibility
- Could be replaced with record when structure stabilizes

**Mapping:**
```java
DesignSpec spec = yamlMapper.readValue(yamlContent, DesignSpec.class);
```
- Jackson YAML mapper converts string to object
- Type-safe access to YAML data
- Schema validation happens at runtime

---

### 4. Infrastructure Layer

**Location:** `src/main/java/dev/norbu/orchestra/infrastructure/opencode/`

**Purpose:** Integrates with external OpenCode service.

#### OpenCodeClient

**Location:** `src/main/java/dev/norbu/orchestra/infrastructure/opencode/OpenCodeClient.java`

**Role:** HTTP client for OpenCode API

**Implementation:**
```java
private final RestClient restClient;

public OpenCodeClient(@Value("${orchestra.opencode.base-url:http://localhost:3000}") String baseUrl) {
    this.restClient = RestClient.builder().baseUrl(baseUrl).build();
}
```

**Key Methods:**

**Create Session:**
```java
@Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000))
public OpenCodeSessionResponse createSession(String projectPath, String agentId)
```
- Creates new chat session
- Retryable for network resilience
- Configurable base URL via Spring properties

**Send Message:**
```java
@Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000))
public OpenCodeMessageResponse sendMessage(String sessionId, String message)
```
- Sends user message to session
- Returns message metadata

**Get Messages:**
```java
@Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000))
public List<OpenCodeMessageResponse> getMessages(String sessionId)
```
- Retrieves message history
- Returns array of messages
- Used for completion detection

**Resilience Pattern:**
```java
@Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000))
```
- Spring Retry integration
- Exponential backoff could be configured
- Automatic retry on transient failures

#### MockOpenCodeClient

**Location:** `src/main/java/dev/norbu/orchestra/infrastructure/opencode/MockOpenCodeClient.java`

**Role:** Test double for development/testing

**Purpose:**
- Simulates OpenCode behavior without external dependency
- Enables fast local development
- Supports integration testing

**Implementation Strategy:**
- In-memory message storage
- Pre-programmed responses
- Mimics OpenCode API contract

**Activation:**
- Spring profile `dev`
- Allows switching between real and mock implementations

---

## Cross-Cutting Concerns

### Dependency Injection

**Framework:** Spring Framework with Constructor Injection

```java
@Service
@RequiredArgsConstructor
public class OrchestrationService {
    private final WorkflowRepository workflowRepository;
    private final TaskRepository taskRepository;
    // ...
}
```

**Benefits:**
- Immutable dependencies
- Explicit dependencies
- Easier testing
- Lombok `@RequiredArgsConstructor` reduces boilerplate

### Scheduling

**Framework:** Spring Scheduling

```java
@Scheduled(fixedDelay = 5000)
public void pollTasks() { ... }
```

**Configuration:**
- Fixed delay between executions
- 5-second interval
- Enabled via `@EnableScheduling` in main application

### Transaction Management

**Framework:** Spring Data JPA

```java
@Transactional
public UUID startWorkflow(String goal) { ... }

@EventListener
@Transactional
public void onTaskCompleted(TaskCompletedEvent event) { ... }
```

**Granularity:**
- Transaction boundaries at service method level
- Network calls excluded from transactions
- Ensures atomic state transitions

### Auditing

**Framework:** Spring Data JPA Auditing

```java
@EnableJpaAuditing
public class OrchestraApplication { ... }

@EntityListeners(AuditingEntityListener.class)
public class Workflow {
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    // ...
}
```

**Benefits:**
- Automatic timestamp management
- No manual timestamp setting
- Consistent across all entities

### Configuration

**Location:** `src/main/resources/application.yaml`

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/mydatabase
    username: ${DB_USERNAME:myuser}
    password: ${DB_PASSWORD:secret}

orchestra:
  opencode:
    base-url: ${OPENCODE_URL:http://localhost:3001}
```

**Features:**
- Environment variable support
- Default values
- External service configuration

### Retry Logic

**Framework:** Spring Retry

```java
@EnableRetry
public class OrchestraApplication { ... }

@Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000))
public OpenCodeSessionResponse createSession(...) { ... }
```

**Configuration:**
- 3 attempts per operation
- 1-second backoff delay
- Applied at method level

### Validation

**Framework:** Jakarta Bean Validation

```java
@Data
@Builder
public class StartWorkflowRequest {
    @NotBlank(message = "The goal of the workflow must be specified")
    private String goal;
}

@PostMapping
public ResponseEntity<WorkflowResponse> start(@Valid @RequestBody StartWorkflowRequest request)
```

**Benefits:**
- Declarative validation rules
- Automatic validation on controller entry
- Clear error messages

---

## Design Patterns Summary

### Patterns Used

1. **Layered Architecture**: Clear separation between API, Service, Domain, and Infrastructure layers

2. **Repository Pattern**: Data access abstraction via JPA repositories

3. **DTO Pattern**: API contracts separate from domain models

4. **Event-Driven Architecture**: Decoupled communication via Spring's event bus

5. **Builder Pattern**: Object construction via Lombok @Builder

6. **Strategy Pattern (Implicit)**: Different handling for different agent types

7. **Template Method (Implicit)**: Base workflow with customizable steps per agent

8. **Singleton Pattern**: Spring beans are singletons by default

### SOLID Principles

**Single Responsibility:**
- Each class has one primary responsibility
- Controller handles HTTP, Service handles business logic, Repository handles data

**Open/Closed:**
- New agent types can be added without modifying existing code
- Event listeners can be added without changing publishers

**Liskov Substitution:**
- MockOpenCodeClient can substitute for OpenCodeClient

**Interface Segregation:**
- Repository interfaces are focused and specific

**Dependency Inversion:**
- Service layer depends on abstractions (repository interfaces), not implementations

---

## Extension Points

The architecture supports several extension points:

1. **New Agent Types:**
   - Add new Agent entity with unique name
   - Add handler in WorkflowStateEngine
   - Define new value object for agent outputs

2. **Alternative Task Completion Detection:**
   - Implement additional patterns in `checkProgress`
   - Support non-YAML artifacts
   - Add content-type specific parsers

3. **New Workflow Templates:**
   - Create new orchestrator methods
   - Define task generation logic
   - Register new event handlers

4. **Alternative Storage:**
   - Replace JPA with NoSQL
   - Implement custom Repository interfaces
   - Maintain same service layer APIs

5. **Async Processing:**
   - Switch from polling to event-driven
   - Implement message queue integration
   - Add @Async on service methods

---

## Summary

The Orchestra system demonstrates a well-structured, layered architecture following Spring Boot best practices:

- **Clear separation of concerns** across API, Service, Domain, and Infrastructure layers
- **Decoupled communication** via events
- **Resilient integration** with retry logic and mock implementations
- **Type-safe data transfer** using records and DTOs
- **Database optimization** with indexed queries and audit trails
- **Extensibility** through event listeners and repository patterns

The architecture successfully balances simplicity (polling, simple state machine) with robustness (transactions, retries, validation) and is well-positioned for future enhancements.
