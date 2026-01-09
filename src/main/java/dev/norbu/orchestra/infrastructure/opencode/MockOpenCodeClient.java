package dev.norbu.orchestra.infrastructure.opencode;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A mock implementation of the OpenCode client to simulate agent behavior during development.
 */
@Service
@Primary
@Profile("dev")
@Slf4j
public class MockOpenCodeClient extends OpenCodeClient {

    private final Map<String, String> sessionAgents = new ConcurrentHashMap<>();
    private final Map<String, List<OpenCodeMessageResponse>> sessionMessages = new ConcurrentHashMap<>();

    public MockOpenCodeClient() {
        super("http://localhost:9999");
    }

    @Override
    public OpenCodeSessionResponse createSession(String projectPath, String agentId) {
        String sessionId = UUID.randomUUID().toString();
        sessionAgents.put(sessionId, agentId);
        sessionMessages.put(sessionId, new ArrayList<>());
        log.info("[MOCK] Created session {} for agent {}", sessionId, agentId);
        return new OpenCodeSessionResponse() {{
            setSessionId(sessionId);
            setStatus("ACTIVE");
        }};
    }

    @Override
    public OpenCodeMessageResponse sendMessage(String sessionId, String message) {
        log.info("[MOCK] Received message in session {}: {}", sessionId, message);
        
        // Record user message
        OpenCodeMessageResponse userMsg = new OpenCodeMessageResponse();
        userMsg.setRole("user");
        userMsg.setContent(message);
        sessionMessages.get(sessionId).add(userMsg);

        // Simulate Assistant Response
        String agentId = sessionAgents.get(sessionId);
        String responseContent = "I am processing your request...";

        if ("architect".equalsIgnoreCase(agentId)) {
            responseContent = """
                Based on your requirements, here is the system design:
                
                ```yaml
                protocol_version: 1
                artifact:
                  id: "DESIGN_ARCHITECT"
                  status: "approved"
                architecture:
                  project_type: "Spring Boot Service"
                  components:
                    - name: "UserService"
                      responsibility: "Handles user profiles"
                      dependencies: ["Database"]
                    - name: "AuthService"
                      responsibility: "Handles JWT tokens"
                      dependencies: ["UserService"]
                ```
                """;
        } else {
            responseContent = "Task implementation started for " + agentId;
        }

        OpenCodeMessageResponse assistantMsg = new OpenCodeMessageResponse();
        assistantMsg.setRole("assistant");
        assistantMsg.setContent(responseContent);
        assistantMsg.setComplete(true);
        
        sessionMessages.get(sessionId).add(assistantMsg);
        
        return assistantMsg;
    }

    @Override
    public List<OpenCodeMessageResponse> getMessages(String sessionId) {
        return sessionMessages.getOrDefault(sessionId, List.of());
    }
}
