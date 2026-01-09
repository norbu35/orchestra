package dev.norbu.orchestra.infrastructure.opencode;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class OpenCodeMessageRequest {
    private String content;
    private String role; // "user" or "system"
}
