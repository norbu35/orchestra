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

        if ("oracle".equalsIgnoreCase(agentId)) {
            responseContent = """
                Here is the product specification:
                
                ```yaml
                protocol_version: 1
                artifact:
                  id: "SPEC_ORACLE"
                  status: "approved"
                project:
                  name: "UserManagementSystem"
                  one_liner: "A simple user management service"
                  primary_focus: "technical_task"
                requirements:
                  functional:
                    - id: "FR-1"
                      statement: "Users can register"
                data_and_interfaces:
                  entities:
                    - name: "User"
                      fields: ["id", "email"]
                open_questions: []
                ```
                """;
        } else if ("architect".equalsIgnoreCase(agentId)) {
            responseContent = """
                Based on the SPEC_ORACLE, here is the system design:
                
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
        } else if ("strategist".equalsIgnoreCase(agentId)) {
            responseContent = """
                Here is the execution plan:
                
                ```yaml
                protocol_version: 1
                artifact:
                  id: "PLAN_STRATEGIST"
                  status: "approved"
                summary:
                  total_tasks: 2
                tasks:
                  - id: "T001"
                    title: "Implement UserService"
                    description: "Create User entity and repo"
                    design_refs: ["component:UserService"]
                    acceptance_criteria: []
                  - id: "T002"
                    title: "Implement AuthService"
                    description: "Create JWT logic"
                    design_refs: ["component:AuthService"]
                    acceptance_criteria: []
                ```
                """;
        } else if ("artisan".equalsIgnoreCase(agentId)) {
            responseContent = """
                Task implementation completed successfully.
                
                ```yaml
                protocol_version: 1
                artifact:
                  id: "RESULT_ARTISAN"
                  filename: "RESULT_ARTISAN.yaml"
                  status: "complete"
                inputs:
                  task_id: "T001"
                summary:
                  changes:
                    - "Created domain model"
                    - "Implemented repository"
                    - "Added REST endpoints"
                  acceptance_criteria_status:
                    - criterion: "User can be created"
                      status: "pass"
                      notes: "Verified via integration test"
                    - criterion: "User can be retrieved"
                      status: "pass"
                      notes: "Verified via integration test"
                  tests_run:
                    - "UserServiceTest.testCreateUser"
                    - "UserServiceTest.testGetUser"
                  tests_not_run: []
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
