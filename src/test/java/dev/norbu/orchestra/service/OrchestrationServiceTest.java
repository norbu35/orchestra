package dev.norbu.orchestra.service;

import dev.norbu.orchestra.domain.model.Task;
import dev.norbu.orchestra.domain.model.Workflow;
import dev.norbu.orchestra.domain.repository.TaskRepository;
import dev.norbu.orchestra.domain.repository.WorkflowRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("dev")
public class OrchestrationServiceTest {

    @Autowired
    private OrchestrationService orchestrationService;

    @Autowired
    private WorkflowRepository workflowRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Test
    public void testFullWorkflowCycle() throws InterruptedException {
        // 1. Start Workflow
        UUID workflowId = orchestrationService.startWorkflow("Build a simple user management system");
        
        // 2. Initial state
        List<Task> initialTasks = taskRepository.findAll();
        System.out.println("Initial Tasks: " + initialTasks.size());
        for (Task t : initialTasks) {
            System.out.println("Task: " + t.getAssignedAgent().getName() + " Status: " + t.getStatus());
        }
        assertThat(initialTasks).hasSize(1);

        // 3. First poll: Dispatch Architect
        System.out.println("Executing poll 1 (Dispatch)...");
        orchestrationService.pollTasks();
        
        // Verify it moved to IN_PROGRESS
        List<Task> tasksAfterPoll1 = taskRepository.findAll();
        for (Task t : tasksAfterPoll1) {
            System.out.println("Post-Poll 1 Task: " + t.getAssignedAgent().getName() + " Status: " + t.getStatus());
        }
        
        Task architectTask = tasksAfterPoll1.stream()
                .filter(t -> t.getAssignedAgent().getName().equals("architect"))
                .findFirst().orElseThrow();
        // It might be COMPLETED already if the mock is fast
        assertThat(architectTask.getStatus()).isIn(Task.Status.IN_PROGRESS, Task.Status.COMPLETED);

        // 4. Verification: The State Engine should have automatically spawned Artisan tasks
        List<Task> artisanTasks = tasksAfterPoll1.stream()
                .filter(t -> t.getAssignedAgent().getName().equals("artisan"))
                .toList();

        assertThat(artisanTasks).hasSize(2);
        assertThat(artisanTasks).extracting(Task::getTitle)
                .containsExactlyInAnyOrder("Implement UserService", "Implement AuthService");
        
        // 5. Next poll: Should dispatch the Artisan tasks
        System.out.println("Executing poll 2 (Dispatch Artisans)...");
        orchestrationService.pollTasks();
        
        List<Task> finalTasks = taskRepository.findAll();
        for (Task t : finalTasks) {
            if ("artisan".equals(t.getAssignedAgent().getName())) {
                assertThat(t.getStatus()).isIn(Task.Status.IN_PROGRESS, Task.Status.COMPLETED);
            }
        }
    }
}
