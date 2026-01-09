package dev.norbu.orchestra.infrastructure.opencode;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpenCodeMessageResponse {
    private String messageId;
    private String content;
    private String role;
    private boolean isComplete;
}
