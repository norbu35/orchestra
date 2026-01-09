package dev.norbu.orchestra.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Event published when a task permanently fails.
 * Used for monitoring, alerting, and debugging.
 */
public record TaskFailedEvent(
        UUID taskId,
        UUID workflowId,
        String taskTitle,
        String failureReason,
        int retryCount,
        Instant timestamp
) {
}
