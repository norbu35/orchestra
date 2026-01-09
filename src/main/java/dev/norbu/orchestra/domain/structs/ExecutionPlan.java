package dev.norbu.orchestra.domain.structs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * Strong types matching the output_template_yaml in strategist.md
 */
public record ExecutionPlan(
    @JsonProperty("protocol_version") Integer protocolVersion,
    ArtifactMeta artifact,
    InputsMeta inputs,
    SummaryMeta summary,
    List<Milestone> milestones,
    List<PlanTask> tasks,
    @JsonProperty("work_streams") List<WorkStream> workStreams,
    @JsonProperty("critical_path") List<String> criticalPath,
    @JsonProperty("blocked_tasks") List<String> blockedTasks,
    @JsonProperty("open_questions") List<String> openQuestions,
    List<String> risks,
    @JsonProperty("requirement_coverage") List<String> requirementCoverage
) {
    public record ArtifactMeta(String id, String filename, String status) {}
    public record InputsMeta(@JsonProperty("design_spec") String designSpec, @JsonProperty("prd_spec") String prdSpec) {}

    public record SummaryMeta(
        @JsonProperty("total_tasks") Integer totalTasks,
        @JsonProperty("total_estimated_days") Double totalEstimatedDays,
        @JsonProperty("critical_path_days") Double criticalPathDays,
        String parallelizability,
        @JsonProperty("blocked_tasks") Integer blockedTasks,
        Integer unknowns
    ) {}

    public record Milestone(
        String id,
        String name,
        String description,
        @JsonProperty("exit_criteria") List<String> exitCriteria,
        List<String> tasks
    ) {}

    public record PlanTask(
        String id,
        String title,
        String area,
        String description,
        @JsonProperty("requirement_refs") List<String> requirementRefs,
        @JsonProperty("design_refs") List<String> designRefs,
        @JsonProperty("depends_on") List<String> dependsOn,
        @JsonProperty("blocked_by") List<String> blockedBy,
        @JsonProperty("parallelizable_with") List<String> parallelizableWith,
        @JsonProperty("estimate_days") Double estimateDays,
        String complexity,
        @JsonProperty("risk_level") String riskLevel,
        @JsonProperty("on_critical_path") Boolean onCriticalPath,
        @JsonProperty("acceptance_criteria") List<AcceptanceCriterion> acceptanceCriteria,
        @JsonProperty("tests_required") List<String> testsRequired,
        @JsonProperty("test_names") List<String> testNames,
        List<String> deliverables,
        String notes
    ) {}

    public record AcceptanceCriterion(
        String criterion,
        VerifyMethod verify
    ) {}

    public record VerifyMethod(String type, String value) {}

    public record WorkStream(
        String name,
        List<String> tasks,
        @JsonProperty("can_parallelize") Boolean canParallelize
    ) {}
}
