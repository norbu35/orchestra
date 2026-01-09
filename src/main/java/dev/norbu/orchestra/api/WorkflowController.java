package dev.norbu.orchestra.api;

import dev.norbu.orchestra.api.dto.StartWorkflowRequest;
import dev.norbu.orchestra.api.dto.WorkflowResponse;
import dev.norbu.orchestra.api.dto.WorkflowStatusResponse;
import dev.norbu.orchestra.domain.model.Artifact;
import dev.norbu.orchestra.domain.model.Workflow;
import dev.norbu.orchestra.domain.repository.WorkflowRepository;
import dev.norbu.orchestra.service.OrchestrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/workflows")
@RequiredArgsConstructor
public class WorkflowController {

    private final OrchestrationService orchestrationService;
    private final WorkflowRepository workflowRepository;

    @PostMapping
    public ResponseEntity<WorkflowResponse> start(@Valid @RequestBody StartWorkflowRequest request) {
        UUID id = orchestrationService.startWorkflow(request.getGoal());
        return ResponseEntity.ok(new WorkflowResponse(id, "STARTED"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<WorkflowStatusResponse> getStatus(@PathVariable UUID id) {
        Workflow workflow = workflowRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Workflow not found"));

        return ResponseEntity.ok(WorkflowStatusResponse.builder()
                .id(workflow.getId())
                .title(workflow.getTitle())
                .status(workflow.getStatus().name())
                .tasks(workflow.getTasks().stream()
                        .map(t -> WorkflowStatusResponse.TaskSummary.builder()
                                .id(t.getId())
                                .agent(t.getAssignedAgent().getName())
                                .title(t.getTitle())
                                .status(t.getStatus().name())
                                .artifactNames(t.getOutputArtifacts().stream()
                                        .map(Artifact::getName)
                                        .toList())
                                .build())
                        .toList())
                .build());
    }
}
