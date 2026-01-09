package dev.norbu.orchestra.api.dto.websocket;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class AgentMessage {
    private UUID taskId;
    private String agentName;
    private String content;
    private Instant timestamp;
    private boolean isArtifact;
}
