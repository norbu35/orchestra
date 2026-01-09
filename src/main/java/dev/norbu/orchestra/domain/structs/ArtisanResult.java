package dev.norbu.orchestra.domain.structs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record ArtisanResult(
    @JsonProperty("protocol_version") Integer protocolVersion,
    ArtifactMeta artifact,
    InputsMeta inputs,
    ResultSummary summary,
    List<String> blockers
) {
    public record ArtifactMeta(String id, String filename, String status) {}
    public record InputsMeta(@JsonProperty("task_id") String taskId) {}
    
    public record ResultSummary(
        List<String> changes,
        @JsonProperty("acceptance_criteria_status") List<CriteriaStatus> acceptanceCriteriaStatus,
        @JsonProperty("tests_run") List<String> testsRun,
        @JsonProperty("tests_not_run") List<String> testsNotRun
    ) {}

    public record CriteriaStatus(String criterion, String status, String notes) {}
}
