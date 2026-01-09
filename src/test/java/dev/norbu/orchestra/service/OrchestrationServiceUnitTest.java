package dev.norbu.orchestra.service;

import dev.norbu.orchestra.api.dto.websocket.AgentMessage;
import dev.norbu.orchestra.domain.model.Agent;
import dev.norbu.orchestra.domain.model.Task;
import dev.norbu.orchestra.domain.model.Workflow;
import dev.norbu.orchestra.domain.repository.AgentRepository;
import dev.norbu.orchestra.domain.repository.ArtifactRepository;
import dev.norbu.orchestra.domain.repository.TaskRepository;
import dev.norbu.orchestra.domain.repository.WorkflowRepository;
import dev.norbu.orchestra.infrastructure.opencode.OpenCodeClient;
import dev.norbu.orchestra.infrastructure.opencode.OpenCodeMessageResponse;
import dev.norbu.orchestra.service.storage.ArtifactStorageService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class OrchestrationServiceUnitTest {

    @Mock private WorkflowRepository workflowRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private AgentRepository agentRepository;
    @Mock private ArtifactRepository artifactRepository;
    @Mock private OpenCodeClient openCodeClient;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private ArtifactStorageService artifactStorageService;
    private MeterRegistry meterRegistry;
    @Mock private SimpMessagingTemplate messagingTemplate;

    private OrchestrationService orchestrationService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();

        orchestrationService = new OrchestrationService(
                workflowRepository, taskRepository, agentRepository, artifactRepository,
                openCodeClient, eventPublisher, artifactStorageService, meterRegistry, messagingTemplate
        );
        orchestrationService.init(); // Initialize metrics
        ReflectionTestUtils.setField(orchestrationService, "taskTimeoutMinutes", 30);
    }

    @Test
    void sendUserReply_ShouldSendToOpenCodeAndBroadcast() {
        UUID taskId = UUID.randomUUID();
        String sessionId = "sess-123";
        String userContent = "User Reply";

        Task task = Task.builder()
                .id(taskId)
                .status(Task.Status.IN_PROGRESS)
                .externalSessionId(sessionId)
                .build();

        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));

        orchestrationService.sendUserReply(taskId, userContent);

        verify(openCodeClient).sendMessage(sessionId, userContent);
        verify(messagingTemplate).convertAndSend(eq("/topic/tasks/" + taskId + "/chat"), any(AgentMessage.class));
    }

    @Test
    void sendUserReply_ShouldFail_IfTaskNotInProgress() {
        UUID taskId = UUID.randomUUID();
        Task task = Task.builder().id(taskId).status(Task.Status.PENDING).build();

        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));

        assertThatThrownBy(() -> orchestrationService.sendUserReply(taskId, "test"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("not in progress");
    }

    @Test
    void pollTasks_checkProgress_ShouldBroadcastAgentMessages() {
        // Setup
        UUID taskId = UUID.randomUUID();
        String sessionId = "sess-123";
        Agent agent = Agent.builder().name("oracle").build();
        Workflow workflow = Workflow.builder().id(UUID.randomUUID()).build();
        
        Task task = Task.builder()
                .id(taskId)
                .workflow(workflow)
                .status(Task.Status.IN_PROGRESS)
                .externalSessionId(sessionId)
                .assignedAgent(agent)
                .lastMessageCount(0)
                .updatedAt(Instant.now())
                .build();

        when(taskRepository.findByStatus(Task.Status.PENDING)).thenReturn(Collections.emptyList());
        when(taskRepository.findByStatus(Task.Status.IN_PROGRESS)).thenReturn(List.of(task));
        
        // Mock OpenCode response (Agent asks a question)
        OpenCodeMessageResponse msg = OpenCodeMessageResponse.builder()
                .role("assistant")
                .content("What is the project type?")
                .build();
        when(openCodeClient.getMessages(sessionId)).thenReturn(List.of(msg));

        // Execute
        orchestrationService.pollTasks();

        // Verify
        ArgumentCaptor<AgentMessage> captor = ArgumentCaptor.forClass(AgentMessage.class);
        verify(messagingTemplate).convertAndSend(eq("/topic/tasks/" + taskId + "/chat"), captor.capture());
        
        AgentMessage broadcasted = captor.getValue();
        assertThat(broadcasted.getContent()).isEqualTo("What is the project type?");
        assertThat(broadcasted.getAgentName()).isEqualTo("oracle");

        // Verify task updated (message count increased)
        verify(taskRepository).save(task);
        assertThat(task.getLastMessageCount()).isEqualTo(1);
        
        // Verify task NOT completed (no YAML)
        assertThat(task.getStatus()).isEqualTo(Task.Status.IN_PROGRESS);
    }
}
