package dev.norbu.orchestra.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.UUID;

@Data
@AllArgsConstructor
public class WorkflowResponse {
    private UUID workflowId;
    private String status;
}
