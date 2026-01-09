package dev.norbu.orchestra.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.norbu.orchestra.domain.model.Agent;
import dev.norbu.orchestra.domain.model.Task;
import dev.norbu.orchestra.domain.model.Workflow;
import dev.norbu.orchestra.domain.repository.AgentRepository;
import dev.norbu.orchestra.domain.repository.TaskRepository;
import dev.norbu.orchestra.domain.repository.WorkflowRepository;
import dev.norbu.orchestra.domain.structs.DesignSpec;
import dev.norbu.orchestra.domain.structs.ExecutionPlan;
import dev.norbu.orchestra.domain.structs.ProductSpec;
import dev.norbu.orchestra.event.TaskCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class WorkflowStateEngine {

    private final TaskRepository taskRepository;
    private final AgentRepository agentRepository;
    private final WorkflowRepository workflowRepository;
    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());

    @EventListener
    @Transactional
    public void onTaskCompleted(TaskCompletedEvent event) {
        Task task = taskRepository.findById(event.taskId())
                .orElseThrow(() -> new RuntimeException("Task not found: " + event.taskId()));

        String agentName = task.getAssignedAgent().getName();
        log.info("Processing completion of task {} for agent {}", task.getId(), agentName);

        if ("oracle".equalsIgnoreCase(agentName)) {
            handleOracleCompletion(task, event.artifactContent());
        } else if ("architect".equalsIgnoreCase(agentName)) {
            handleArchitectCompletion(task, event.artifactContent());
        } else if ("strategist".equalsIgnoreCase(agentName)) {
            handleStrategistCompletion(task, event.artifactContent());
        } else if ("artisan".equalsIgnoreCase(agentName)) {
            handleArtisanCompletion(task);
        }
    }

    private void handleOracleCompletion(Task task, String yamlContent) {
        try {
            ProductSpec spec = yamlMapper.readValue(yamlContent, ProductSpec.class);
            log.info("Successfully parsed Product Spec for: {}", spec.project().name());

            Agent architect = agentRepository.findByName("architect")
                    .orElseGet(() -> agentRepository.save(Agent.builder()
                            .name("architect")
                            .description("System Architect")
                            .opencodeId("architect")
                            .createdAt(Instant.now())
                            .build()));

            Task architectTask = Task.builder()
                    .workflow(task.getWorkflow())
                    .assignedAgent(architect)
                    .title("Architecture Design")
                    .inputContext(yamlContent) 
                    .status(Task.Status.PENDING)
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            taskRepository.save(architectTask);

        } catch (Exception e) {
            log.error("Failed to parse Oracle artifact for task {}", task.getId(), e);
        }
    }

    private void handleArchitectCompletion(Task task, String yamlContent) {
        try {
            DesignSpec spec = yamlMapper.readValue(yamlContent, DesignSpec.class);
            log.info("Successfully parsed Architect design. Spawning Strategist.");

            Agent strategist = agentRepository.findByName("strategist")
                    .orElseGet(() -> agentRepository.save(Agent.builder()
                            .name("strategist")
                            .description("Implementation Planner")
                            .opencodeId("strategist")
                            .createdAt(Instant.now())
                            .build()));
            
            Task strategistTask = Task.builder()
                    .workflow(task.getWorkflow())
                    .assignedAgent(strategist)
                    .title("Implementation Planning")
                    .inputContext(yamlContent)
                    .status(Task.Status.PENDING)
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            taskRepository.save(strategistTask);

        } catch (Exception e) {
            log.error("Failed to parse Architect artifact for task {}", task.getId(), e);
        }
    }

    private void handleStrategistCompletion(Task task, String yamlContent) {
        try {
            ExecutionPlan plan = yamlMapper.readValue(yamlContent, ExecutionPlan.class);
            log.info("Successfully parsed Execution Plan. Spawning {} Artisan tasks.", plan.tasks().size());

            Agent artisan = agentRepository.findByName("artisan")
                    .orElseGet(() -> agentRepository.save(Agent.builder()
                            .name("artisan")
                            .description("Software Artisan")
                            .opencodeId("artisan")
                            .createdAt(Instant.now())
                            .build()));

            for (ExecutionPlan.PlanTask planTask : plan.tasks()) {
                String artifactPath = ".orchestra/artifacts/RESULT_" + planTask.id() + ".yaml";
                
                String context = String.format("""
                        Task ID: %s
                        Artifact file: %s
                        Tests directory: src/test/java
                        Tests manifest: .orchestra/artifacts/tests.yaml
                        
                        Title: %s
                        Description: %s
                        Design Refs: %s
                        Acceptance Criteria: %s
                        Notes: %s
                        """, 
                        planTask.id(),
                        artifactPath,
                        planTask.title(), 
                        planTask.description(),
                        planTask.designRefs(),
                        planTask.acceptanceCriteria(),
                        planTask.notes()
                );

                Task artisanTask = Task.builder()
                        .workflow(task.getWorkflow())
                        .assignedAgent(artisan)
                        .title(planTask.title())
                        .inputContext(context)
                        .status(Task.Status.PENDING)
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build();
                
                taskRepository.save(artisanTask);
            }

        } catch (Exception e) {
            log.error("Failed to parse Strategist artifact for task {}", task.getId(), e);
        }
    }

import dev.norbu.orchestra.domain.structs.ArtisanResult;

@Service
@Slf4j
@RequiredArgsConstructor
public class WorkflowStateEngine {
    // ... fields ...

    @EventListener
    @Transactional
    public void onTaskCompleted(TaskCompletedEvent event) {
        // ... (other checks) ...
        if ("artisan".equalsIgnoreCase(agentName)) {
            handleArtisanCompletion(task, event.artifactContent());
        }
    }

    // ... (other handlers) ...

    private void handleArtisanCompletion(Task task, String yamlContent) {
        try {
            ArtisanResult result = yamlMapper.readValue(yamlContent, ArtisanResult.class);
            
            if (!"complete".equalsIgnoreCase(result.artifact().status())) {
                log.warn("Artisan task {} reported status: {}. Marking as FAILED.", task.getId(), result.artifact().status());
                task.setStatus(Task.Status.FAILED);
                taskRepository.save(task);
                return;
            }

            // Optional: Check specific criteria status
            boolean allCriteriaPassed = result.summary().acceptanceCriteriaStatus().stream()
                    .allMatch(c -> "pass".equalsIgnoreCase(c.status()));
            
            if (!allCriteriaPassed) {
                log.warn("Artisan task {} completed but some criteria failed.", task.getId());
                // Decide policy: fail task or proceed? For now, proceed but log.
            }

            log.info("Artisan task {} verified complete.", task.getId());
            
            List<Task> allTasks = taskRepository.findByWorkflowId(task.getWorkflow().getId());
            boolean allDone = allTasks.stream()
                    .allMatch(t -> t.getStatus() == Task.Status.COMPLETED);
                    
            if (allDone) {
                Workflow workflow = task.getWorkflow();
                log.info("All tasks completed. Marking workflow {} as COMPLETED.", workflow.getId());
                workflow.setStatus(Workflow.Status.COMPLETED);
                workflow.setUpdatedAt(Instant.now());
                workflowRepository.save(workflow);
            }

        } catch (Exception e) {
            log.error("Failed to parse Artisan artifact for task {}", task.getId(), e);
            // Don't fail the task automatically on parse error to allow manual review, or fail it?
            // Safer to fail it in a strict system.
            task.setStatus(Task.Status.FAILED);
            taskRepository.save(task);
        }
    }
}