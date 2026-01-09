package dev.norbu.orchestra.domain.structs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * Strong types matching the output_template_yaml in oracle.md
 */
public record ProductSpec(
    @JsonProperty("protocol_version") Integer protocolVersion,
    ArtifactMeta artifact,
    ProjectMeta project,
    DocumentationMeta documentation,
    RequirementsMeta requirements,
    @JsonProperty("data_and_interfaces") DataInterfacesMeta dataAndInterfaces,
    @JsonProperty("open_questions") List<String> openQuestions,
    List<String> assumptions,
    List<RiskMeta> risks
) {
    public record ArtifactMeta(String id, String filename, String status) {}
    
    public record ProjectMeta(
        String name,
        @JsonProperty("one_liner") String oneLiner,
        @JsonProperty("primary_focus") String primaryFocus,
        String description,
        @JsonProperty("primary_workflows") List<String> primaryWorkflows,
        @JsonProperty("in_scope") List<String> inScope,
        @JsonProperty("out_of_scope") List<String> outOfScope,
        @JsonProperty("success_criteria") List<SuccessCriteria> successCriteria,
        ConstraintsMeta constraints
    ) {}

    public record SuccessCriteria(String criteria, @JsonProperty("validation_method") String validationMethod) {}

    public record ConstraintsMeta(
        String platform,
        @JsonProperty("tech_stack") String techStack,
        String environment,
        List<String> integrations
    ) {}

    public record DocumentationMeta(
        @JsonProperty("required_types") List<String> requiredTypes,
        List<DocLocation> locations
    ) {}
    public record DocLocation(String type, String path) {}

    public record RequirementsMeta(
        List<FunctionalReq> functional,
        NonFunctionalReq nonfunctional
    ) {}

    public record FunctionalReq(
        String id,
        String statement,
        String priority,
        @JsonProperty("acceptance_criteria") List<String> acceptanceCriteria
    ) {}

    public record NonFunctionalReq(
        List<String> performance,
        List<String> security,
        List<String> reliability
    ) {}

    public record DataInterfacesMeta(
        List<EntityMeta> entities,
        @JsonProperty("external_apis") List<ApiMeta> externalApis
    ) {}

    public record EntityMeta(String name, List<String> fields) {}
    public record ApiMeta(String name, String purpose) {}

    public record RiskMeta(String risk, String impact, String mitigation) {}
}
