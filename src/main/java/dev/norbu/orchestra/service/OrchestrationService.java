package dev.norbu.orchestra.service;

import dev.norbu.orchestra.domain.model.Agent;
import dev.norbu.orchestra.domain.model.Artifact;
import dev.norbu.orchestra.domain.model.Task;
import dev.norbu.orchestra.domain.model.Workflow;
import dev.norbu.orchestra.domain.repository.AgentRepository;
import dev.norbu.orchestra.domain.repository.ArtifactRepository;
import dev.norbu.orchestra.domain.repository.TaskRepository;
import dev.norbu.orchestra.domain.repository.WorkflowRepository;
import dev.norbu.orchestra.infrastructure.opencode.OpenCodeClient;
import dev.norbu.orchestra.infrastructure.opencode.OpenCodeMessageResponse;
import dev.norbu.orchestra.infrastructure.opencode.OpenCodeSessionResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.norbu.orchestra.event.TaskCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    private static final Pattern YAML_BLOCK_PATTERN = Pattern.compile("```yaml\\s*([\\s\\S]*?)\\s*```");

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

        Agent architect = agentRepository.findByName("architect")
                .orElseGet(() -> agentRepository.save(Agent.builder()
                        .name("architect")
                        .description("System Architect")
                        .opencodeId("architect")
                        .createdAt(Instant.now())
                        .build()));

        Task task = Task.builder()
                .workflow(workflow)
                .assignedAgent(architect)
                .title("Architecture Design")
                .inputContext(goal)
                .status(Task.Status.PENDING) // Set to PENDING, pollTasks will dispatch it
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        
        workflow.getTasks().add(task);
        taskRepository.save(task);

        return workflow.getId();
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void pollTasks() {
        // 1. Dispatch PENDING tasks
        List<Task> pendingTasks = taskRepository.findAll().stream()
                .filter(t -> t.getStatus() == Task.Status.PENDING)
                .toList();
        for (Task task : pendingTasks) {
            dispatchToOpenCode(task);
        }

        // 2. Check IN_PROGRESS tasks
        List<Task> activeTasks = taskRepository.findAll().stream()
                .filter(t -> t.getStatus() == Task.Status.IN_PROGRESS)
                .toList();
        for (Task task : activeTasks) {
            checkProgress(task);
        }
    }

    private void dispatchToOpenCode(Task task) {
        try {
            OpenCodeSessionResponse session = openCodeClient.createSession(".", task.getAssignedAgent().getOpencodeId());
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

            OpenCodeMessageResponse lastMessage = messages.getLast();

            if ("assistant".equalsIgnoreCase(lastMessage.getRole())) {
                Matcher matcher = YAML_BLOCK_PATTERN.matcher(lastMessage.getContent());
                if (matcher.find()) {
                    String yaml = matcher.group(1);
                    completeTask(task, yaml);
                }
            }
        } catch (Exception e) {
            log.error("Error polling task {}", task.getId(), e);
        }
    }

    private void completeTask(Task task, String yamlContent) {
        log.info("Task {} completed. Capturing artifact.", task.getId());
        
        Artifact artifact = Artifact.builder()
                .task(task)
                .name(task.getAssignedAgent().getName().toUpperCase() + "_SPEC.yaml")
                .type("application/yaml")
                .content(yamlContent)
                .createdAt(Instant.now())
                .build();
        artifactRepository.save(artifact);

        task.setStatus(Task.Status.COMPLETED);
        task.setUpdatedAt(Instant.now());
        taskRepository.save(task);

        // Notify the state engine
        eventPublisher.publishEvent(new TaskCompletedEvent(task.getId(), yamlContent));
    }
}