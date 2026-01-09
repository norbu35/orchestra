package dev.norbu.orchestra.infrastructure.opencode;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class OpenCodeSessionRequest {
    private String projectPath; // The local path to the project to work on
    private String agentId; // The ID of the agent (e.g., "architect")
}
