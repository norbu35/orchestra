package dev.norbu.orchestra.domain.structs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * Strong types matching the output_template_yaml in architect.md
 */
public record DesignSpec(
    @JsonProperty("protocol_version") Integer protocolVersion,
    ArtifactMeta artifact,
    InputsMeta inputs,
    Architecture architecture,
    List<ApiSpec> apis,
    DataModel dataModel,
    List<Subsystem> subsystems,
    @JsonProperty("requirement_mapping") List<RequirementMap> requirementMapping,
    @JsonProperty("open_questions") List<Map<String, Object>> openQuestions
) {
    public record ArtifactMeta(String id, String filename, String status) {}
    public record InputsMeta(String sourceSpec, List<String> assumptions) {}
    
    public record Architecture(
        String overview,
        @JsonProperty("project_type") String projectType,
        @JsonProperty("repository_structure") List<RepoPath> repositoryStructure,
        List<Component> components
    ) {}

    public record RepoPath(String path, String description) {}
    
    public record Component(
        String name,
        String responsibility,
        List<String> dependencies
    ) {}

    public record ApiSpec(
        String name,
        String purpose,
        List<Endpoint> endpoints
    ) {}

    public record Endpoint(
        String method,
        String path,
        String description
    ) {}

    public record DataModel(List<Entity> entities) {}
    
    public record Entity(
        String name,
        List<Field> fields
    ) {}

    public record Field(String name, String type) {}

    public record Subsystem(
        String name,
        String status,
        String rationale
    ) {}

    public record RequirementMap(
        @JsonProperty("requirement_id") String requirementId,
        @JsonProperty("design_elements") List<Map<String, String>> designElements
    ) {}
}
