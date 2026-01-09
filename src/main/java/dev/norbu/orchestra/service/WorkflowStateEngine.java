package dev.norbu.orchestra.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import dev.norbu.orchestra.domain.model.Agent;
import dev.norbu.orchestra.domain.model.Task;
import dev.norbu.orchestra.domain.repository.AgentRepository;
import dev.norbu.orchestra.domain.repository.TaskRepository;
import dev.norbu.orchestra.domain.structs.DesignSpec;
import dev.norbu.orchestra.event.TaskCompletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@Slf4j
@RequiredArgsConstructor
public class WorkflowStateEngine {

    private final TaskRepository taskRepository;
    private final AgentRepository agentRepository;
    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());

    @EventListener
    @Transactional
    public void onTaskCompleted(TaskCompletedEvent event) {
        Task task = taskRepository.findById(event.taskId())
                .orElseThrow(() -> new RuntimeException("Task not found: " + event.taskId()));

        String agentName = task.getAssignedAgent().getName();
        log.info("Processing completion of task {} for agent {}", task.getId(), agentName);

        if ("architect".equalsIgnoreCase(agentName)) {
            handleArchitectCompletion(task, event.artifactContent());
        } else if ("artisan".equalsIgnoreCase(agentName)) {
            handleArtisanCompletion(task);
        }
    }

    private void handleArchitectCompletion(Task task, String yamlContent) {
        try {
            DesignSpec spec = yamlMapper.readValue(yamlContent, DesignSpec.class);
            log.info("Successfully parsed Architect design for project: {}", 
                    spec.architecture().projectType());

            Agent artisan = agentRepository.findByName("artisan")
                    .orElseGet(() -> agentRepository.save(Agent.builder()
                            .name("artisan")
                            .description("Software Artisan")
                            .opencodeId("artisan")
                            .createdAt(Instant.now())
                            .build()));

            // For each component in the design, create a task for the Artisan
            for (DesignSpec.Component component : spec.architecture().components()) {
                log.info("Spawning Artisan task for component: {}", component.name());
                
                Task artisanTask = Task.builder()
                        .workflow(task.getWorkflow())
                        .assignedAgent(artisan)
                        .title("Implement " + component.name())
                        .inputContext(String.format(
                                "Component: %s\nResponsibility: %s\nDependencies: %s",
                                component.name(), 
                                component.responsibility(),
                                String.join(", ", component.dependencies())
                        ))
                        .status(Task.Status.PENDING)
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build();
                
                taskRepository.save(artisanTask);
                // Note: OrchestrationService pollTasks or a dedicated dispatcher 
                // will pick up PENDING tasks and send them to OpenCode.
            }

        } catch (Exception e) {
            log.error("Failed to parse Architect artifact for task {}", task.getId(), e);
        }
    }

    private void handleArtisanCompletion(Task task) {
        log.info("Artisan task {} completed. Checking for workflow resolution.", task.getId());
        // Logic to check if all tasks in workflow are done
    }
}
