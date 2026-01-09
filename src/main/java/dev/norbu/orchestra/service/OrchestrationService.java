package dev.norbu.orchestra.service;

import dev.norbu.orchestra.api.dto.websocket.AgentMessage;
import dev.norbu.orchestra.domain.model.Agent;
import dev.norbu.orchestra.domain.model.Artifact;
import dev.norbu.orchestra.domain.model.Task;
import dev.norbu.orchestra.domain.model.Workflow;
import dev.norbu.orchestra.domain.repository.AgentRepository;
import dev.norbu.orchestra.domain.repository.ArtifactRepository;
import dev.norbu.orchestra.domain.repository.TaskRepository;
import dev.norbu.orchestra.domain.repository.WorkflowRepository;
import dev.norbu.orchestra.event.TaskCompletedEvent;
import dev.norbu.orchestra.event.TaskFailedEvent;
import dev.norbu.orchestra.infrastructure.opencode.OpenCodeClient;
import dev.norbu.orchestra.infrastructure.opencode.OpenCodeMessageResponse;
import dev.norbu.orchestra.infrastructure.opencode.OpenCodeSessionResponse;
import dev.norbu.orchestra.service.storage.ArtifactStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

import jakarta.annotation.PostConstruct;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrchestrationService {

    private final WorkflowRepository workflowRepository;
    private final TaskRepository taskRepository;
    private final AgentRepository agentRepository;
    private final ArtifactRepository artifactRepository;
    private final OpenCodeClient openCodeClient;
    private final ApplicationEventPublisher eventPublisher;
    private final ArtifactStorageService artifactStorageService;
    private final MeterRegistry meterRegistry;
    private final SimpMessagingTemplate messagingTemplate;

    @Value("${orchestra.task.timeout-minutes:30}")
    private int taskTimeoutMinutes;

    private static final Pattern YAML_BLOCK_PATTERN = Pattern.compile("```yaml\\s*([\\s\\S]*?)\\s*```");

    // Metrics
    private Counter taskCreatedCounter;
    private Counter taskCompletedCounter;
    private Counter taskFailedCounter;
    private Timer taskDurationTimer;

    @PostConstruct
    public void init() {
        // Initialize metrics
        this.taskCreatedCounter = Counter.builder("orchestra.tasks.created")
                .description("Total number of tasks created")
                .register(meterRegistry);

        this.taskCompletedCounter = Counter.builder("orchestra.tasks.completed")
                .description("Total number of tasks completed")
                .register(meterRegistry);

        this.taskFailedCounter = Counter.builder("orchestra.tasks.failed")
                .description("Total number of tasks failed")
                .register(meterRegistry);

        this.taskDurationTimer = Timer.builder("orchestra.tasks.duration")
                .description("Task execution duration")
                .register(meterRegistry);
    }

    @Transactional
    public UUID startWorkflow(String goal) {
        log.info("Starting new workflow with goal: {}", goal);

        Workflow workflow = Workflow.builder()
                .title("Workflow: " + (goal.length() > 20 ? goal.substring(0, 20) : goal))
                .goal(goal)
                .status(Workflow.Status.RUNNING)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        workflowRepository.save(workflow);

        // Bootstrap Oracle (Requirements Engineer)
        Agent oracle = agentRepository.findByName("oracle")
                .orElseGet(() -> agentRepository.save(Agent.builder()
                        .name("oracle")
                        .description("Requirements Oracle")
                        .opencodeId("oracle")
                        .createdAt(Instant.now())
                        .build()));

        Task task = Task.builder()
                .workflow(workflow)
                .assignedAgent(oracle)
                .title("Requirements Gathering")
                .inputContext(goal)
                .status(Task.Status.PENDING)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        workflow.getTasks().add(task);
        taskRepository.save(task);

        // Record metric for task creation
        taskCreatedCounter.increment();

        return workflow.getId();
    }

    @Scheduled(fixedDelay = 5000)
    public void pollTasks() {
        // 0. Check for timed-out tasks first
        checkForTimedOutTasks();

        // 1. Dispatch PENDING tasks
        List<Task> pendingTasks = taskRepository.findByStatus(Task.Status.PENDING);
        for (Task task : pendingTasks) {
            try {
                dispatchToOpenCode(task);
            } catch (Exception e) {
                log.error("Critical error dispatching task {}", task.getId(), e);
            }
        }

        // 2. Check IN_PROGRESS tasks
        List<Task> activeTasks = taskRepository.findByStatus(Task.Status.IN_PROGRESS);
        for (Task task : activeTasks) {
            try {
                checkProgress(task);
            } catch (Exception e) {
                log.error("Critical error checking task {}", task.getId(), e);
            }
        }
    }

    /**
     * Check for tasks that have exceeded their timeout threshold and mark them as FAILED.
     * This prevents tasks from hanging indefinitely.
     */
    @Transactional
    protected void checkForTimedOutTasks() {
        List<Task> inProgressTasks = taskRepository.findByStatus(Task.Status.IN_PROGRESS);
        Instant timeoutThreshold = Instant.now().minus(Duration.ofMinutes(taskTimeoutMinutes));

        for (Task task : inProgressTasks) {
            if (task.getUpdatedAt().isBefore(timeoutThreshold)) {
                log.warn("Task {} has exceeded timeout of {} minutes. Marking as FAILED.",
                        task.getId(), taskTimeoutMinutes);
                task.setStatus(Task.Status.FAILED);
                                task.setErrorDetails("Task exceeded timeout threshold");
                                taskRepository.save(task);
                
                                // Broadcast workflow update
                                messagingTemplate.convertAndSend("/topic/workflows/" + task.getWorkflow().getId(), "UPDATED");
                
                                // Record failure metric
                                taskFailedCounter.increment();
                // Publish failure event
                eventPublisher.publishEvent(new TaskFailedEvent(
                        task.getId(),
                        task.getWorkflow().getId(),
                        task.getTitle(),
                        "Task exceeded timeout threshold",
                        task.getRetryCount(),
                        Instant.now()
                ));
            }
        }
    }

    // No @Transactional here to avoid holding DB connection during API call
    // But we need to be careful. The save() at the end is transactional.
    private void dispatchToOpenCode(Task task) {
        try {
            OpenCodeSessionResponse session = openCodeClient.createSession(".", task.getAssignedAgent().getOpencodeId());

            // Update state in DB
            task.setExternalSessionId(session.getSessionId());
            task.setStatus(Task.Status.IN_PROGRESS);
            taskRepository.save(task);

            openCodeClient.sendMessage(session.getSessionId(), task.getInputContext());
            log.info("Task {} dispatched to OpenCode session {}", task.getId(), session.getSessionId());
        } catch (Exception e) {
            log.error("Failed to dispatch task {} to OpenCode", task.getId(), e);
            task.setStatus(Task.Status.FAILED);
            taskRepository.save(task);
        }
    }

    private void checkProgress(Task task) {
        try {
            List<OpenCodeMessageResponse> messages = openCodeClient.getMessages(task.getExternalSessionId());
            if (messages.isEmpty()) return;

            int lastCount = task.getLastMessageCount() != null ? task.getLastMessageCount() : 0;
            if (messages.size() <= lastCount) return;

            // Process new messages
            for (int i = lastCount; i < messages.size(); i++) {
                OpenCodeMessageResponse msg = messages.get(i);
                
                // Broadcast to WebSocket
                AgentMessage agentMessage = AgentMessage.builder()
                        .taskId(task.getId())
                        .agentName(task.getAssignedAgent().getName())
                        .content(msg.getContent())
                        .timestamp(Instant.now())
                        .isArtifact(false) // Default
                        .build();

                messagingTemplate.convertAndSend("/topic/tasks/" + task.getId() + "/chat", agentMessage);

                if ("assistant".equalsIgnoreCase(msg.getRole())) {
                    Matcher matcher = YAML_BLOCK_PATTERN.matcher(msg.getContent());
                    if (matcher.find()) {
                        String yaml = matcher.group(1);
                        completeTask(task, yaml);
                        return; // Task completed, stop processing further
                    }
                }
            }

            // Update progress
            task.setLastMessageCount(messages.size());
            task.setUpdatedAt(Instant.now());
            taskRepository.save(task);

        } catch (Exception e) {
            log.error("Error polling task {}", task.getId(), e);
            // Optionally count retries here before failing
        }
    }

    @Transactional
    public void sendUserReply(UUID taskId, String content) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new RuntimeException("Task not found"));

        if (task.getStatus() != Task.Status.IN_PROGRESS) {
            throw new RuntimeException("Task is not in progress. Current status: " + task.getStatus());
        }

        if (task.getExternalSessionId() == null) {
            throw new RuntimeException("Task has no active session");
        }

        // Send to OpenCode
        openCodeClient.sendMessage(task.getExternalSessionId(), content);

        // Broadcast to WebSocket (so UI updates immediately)
        AgentMessage userMessage = AgentMessage.builder()
                .taskId(taskId)
                .agentName("User")
                .content(content)
                .timestamp(Instant.now())
                .isArtifact(false)
                .build();
        
        messagingTemplate.convertAndSend("/topic/tasks/" + taskId + "/chat", userMessage);
    }

    @Transactional
    protected void completeTask(Task task, String yamlContent) {        log.info("Task {} completed. Capturing artifact.", task.getId());

        // Record task duration
        Duration duration = Duration.between(task.getCreatedAt(), Instant.now());
        taskDurationTimer.record(duration);

        Artifact artifact = Artifact.builder()
                .task(task)
                .name(task.getAssignedAgent().getName().toUpperCase() + "_" + getArtifactSuffix(task.getAssignedAgent().getName()))
                .type("application/yaml")
                .content(yamlContent)
                .createdAt(Instant.now())
                .build();
        artifactRepository.save(artifact);
        artifactStorageService.saveArtifact(artifact);

        task.setStatus(Task.Status.COMPLETED);
        task.setUpdatedAt(Instant.now());
        taskRepository.save(task);

        // Broadcast workflow update
        messagingTemplate.convertAndSend("/topic/workflows/" + task.getWorkflow().getId(), "UPDATED");

        // Record completion metric
        taskCompletedCounter.increment();

        // Notify the state engine
        eventPublisher.publishEvent(new TaskCompletedEvent(task.getId(), yamlContent));
    }

    private String getArtifactSuffix(String agentName) {
        if ("oracle".equalsIgnoreCase(agentName)) return "SPEC.yaml";
        if ("architect".equalsIgnoreCase(agentName)) return "DESIGN.yaml";
        if ("strategist".equalsIgnoreCase(agentName)) return "PLAN.yaml";
        return "RESULT.yaml";
    }
}
