package dev.norbu.orchestra.api;

import dev.norbu.orchestra.api.dto.websocket.UserReply;
import dev.norbu.orchestra.service.OrchestrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class WorkflowInteractionController {

    private final OrchestrationService orchestrationService;

    @PostMapping("/{id}/reply")
    public ResponseEntity<Void> replyToTask(@PathVariable UUID id, @RequestBody UserReply reply) {
        orchestrationService.sendUserReply(id, reply.getContent());
        return ResponseEntity.ok().build();
    }
}
