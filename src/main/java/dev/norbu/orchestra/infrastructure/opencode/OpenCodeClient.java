package dev.norbu.orchestra.infrastructure.opencode;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;

@Service
@Slf4j
public class OpenCodeClient {

    private final RestClient restClient;

    public OpenCodeClient(@Value("${orchestra.opencode.base-url:http://localhost:3000}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000))
    public OpenCodeSessionResponse createSession(String projectPath, String agentId) {
        log.info("Creating OpenCode session for agent: {} in project: {}", agentId, projectPath);
        return restClient.post()
                .uri("/api/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(OpenCodeSessionRequest.builder()
                        .projectPath(projectPath)
                        .agentId(agentId)
                        .build())
                .retrieve()
                .body(OpenCodeSessionResponse.class);
    }

    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000))
    public OpenCodeMessageResponse sendMessage(String sessionId, String message) {
        log.info("Sending message to session: {}", sessionId);
        return restClient.post()
                .uri("/api/sessions/{sessionId}/messages", sessionId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(OpenCodeMessageRequest.builder()
                        .content(message)
                        .role("user")
                        .build())
                .retrieve()
                .body(OpenCodeMessageResponse.class);
    }

    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000))
    public List<OpenCodeMessageResponse> getMessages(String sessionId) {
        log.debug("Polling messages for session: {}", sessionId);
        return restClient.get()
                .uri("/api/sessions/{sessionId}/messages", sessionId)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }
}
