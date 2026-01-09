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
        
        // 2. Initial state (Should be Oracle now)
        List<Task> initialTasks = taskRepository.findAll();
        System.out.println("Initial Tasks: " + initialTasks.size());
        assertThat(initialTasks).hasSize(1);
        assertThat(initialTasks.get(0).getAssignedAgent().getName()).isEqualTo("oracle");

        // 3. First poll: Dispatch Oracle -> Oracle Completes -> Spawns Architect
        System.out.println("Executing poll 1 (Oracle Dispatch & Complete)...");
        orchestrationService.pollTasks();
        
        List<Task> tasksAfterPoll1 = taskRepository.findAll();
        Task oracleTask = tasksAfterPoll1.stream()
                .filter(t -> t.getAssignedAgent().getName().equals("oracle"))
                .findFirst().orElseThrow();
        // Mock is fast, so it likely completed
        assertThat(oracleTask.getStatus()).isIn(Task.Status.IN_PROGRESS, Task.Status.COMPLETED);
        
        // Check if Architect was spawned
        Task architectTask = tasksAfterPoll1.stream()
                .filter(t -> t.getAssignedAgent().getName().equals("architect"))
                .findFirst().orElse(null);
        
        if (architectTask == null) {
            // Maybe Oracle just completed but Architect creation didn't happen in same cycle (depends on event listener sync)
            // But since EventListener is synchronous by default, it should be there.
            // Let's poll again to be safe if it was pending dispatch
            System.out.println("Executing extra poll for Architect spawn...");
            orchestrationService.pollTasks();
            tasksAfterPoll1 = taskRepository.findAll();
            architectTask = tasksAfterPoll1.stream()
                    .filter(t -> t.getAssignedAgent().getName().equals("architect"))
                    .findFirst().orElseThrow();
        }

        // 4. Second Poll: Architect Dispatch -> Architect Completes -> Spawns Strategist
        System.out.println("Executing poll 2 (Architect Dispatch & Complete)...");
        orchestrationService.pollTasks();
        
        List<Task> tasksAfterPoll2 = taskRepository.findAll();
        architectTask = tasksAfterPoll2.stream()
                .filter(t -> t.getAssignedAgent().getName().equals("architect"))
                .findFirst().orElseThrow();
        assertThat(architectTask.getStatus()).isIn(Task.Status.IN_PROGRESS, Task.Status.COMPLETED);

        // Check if Strategist was spawned
        Task strategistTask = tasksAfterPoll2.stream()
                .filter(t -> t.getAssignedAgent().getName().equals("strategist"))
                .findFirst().orElse(null);

        if (strategistTask == null) {
            System.out.println("Executing extra poll for Strategist spawn...");
            orchestrationService.pollTasks();
            tasksAfterPoll2 = taskRepository.findAll();
            strategistTask = tasksAfterPoll2.stream()
                    .filter(t -> t.getAssignedAgent().getName().equals("strategist"))
                    .findFirst().orElseThrow();
        }

        // 5. Third Poll: Strategist Dispatch -> Strategist Completes -> Spawns Artisans
        System.out.println("Executing poll 3 (Strategist Dispatch & Complete)...");
        orchestrationService.pollTasks();

        List<Task> tasksAfterPoll3 = taskRepository.findAll();
        strategistTask = tasksAfterPoll3.stream()
                .filter(t -> t.getAssignedAgent().getName().equals("strategist"))
                .findFirst().orElseThrow();
        assertThat(strategistTask.getStatus()).isIn(Task.Status.IN_PROGRESS, Task.Status.COMPLETED);

        // 6. Verification: Artisan tasks spawned
        List<Task> artisanTasks = tasksAfterPoll3.stream()
                .filter(t -> t.getAssignedAgent().getName().equals("artisan"))
                .toList();

        assertThat(artisanTasks).hasSize(2);
        assertThat(artisanTasks).extracting(Task::getTitle)
                .containsExactlyInAnyOrder("Implement UserService", "Implement AuthService");
        
        // 7. Fourth poll: Dispatch Artisans
        System.out.println("Executing poll 4 (Dispatch Artisans)...");
        orchestrationService.pollTasks();
        
        List<Task> finalTasks = taskRepository.findAll();
        for (Task t : finalTasks) {
            if ("artisan".equals(t.getAssignedAgent().getName())) {
                assertThat(t.getStatus()).isIn(Task.Status.IN_PROGRESS, Task.Status.COMPLETED);
            }
        }
    }
}
