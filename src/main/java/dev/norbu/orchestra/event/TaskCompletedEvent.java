package dev.norbu.orchestra.event;

import java.util.UUID;

public record TaskCompletedEvent(UUID taskId, String artifactContent) {
}
