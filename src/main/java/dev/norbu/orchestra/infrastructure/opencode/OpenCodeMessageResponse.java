package dev.norbu.orchestra.infrastructure.opencode;

import lombok.Data;

@Data
public class OpenCodeMessageResponse {
    private String messageId;
    private String content;
    private String role;
    private boolean isComplete;
}
