package dev.norbu.orchestra.api.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
@Builder
public class WorkflowStatusResponse {
    private UUID id;
    private String title;
    private String status;
    private List<TaskSummary> tasks;

    @Data
    @Builder
    public static class TaskSummary {
        private UUID id;
        private String agent;
        private String title;
        private String status;
        private List<String> artifactNames;
    }
}
