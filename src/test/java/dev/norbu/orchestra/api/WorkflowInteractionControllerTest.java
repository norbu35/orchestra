package dev.norbu.orchestra.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.norbu.orchestra.api.dto.websocket.UserReply;
import dev.norbu.orchestra.service.OrchestrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
public class WorkflowInteractionControllerTest {

    private MockMvc mockMvc;

    @Mock
    private OrchestrationService orchestrationService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        WorkflowInteractionController controller = new WorkflowInteractionController(orchestrationService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void replyToTask_ShouldCallServiceAndReturnOk() throws Exception {
        UUID taskId = UUID.randomUUID();
        UserReply reply = new UserReply(taskId, "My Answer");

        mockMvc.perform(post("/api/tasks/{id}/reply", taskId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(reply)))
                .andExpect(status().isOk());

        verify(orchestrationService).sendUserReply(taskId, "My Answer");
    }
}
