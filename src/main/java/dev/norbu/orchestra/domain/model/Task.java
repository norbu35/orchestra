package dev.norbu.orchestra.domain.model;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "tasks", indexes = {
    @Index(name = "idx_task_status", columnList = "status"),
    @Index(name = "idx_task_workflow", columnList = "workflow_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EntityListeners(AuditingEntityListener.class)
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workflow_id", nullable = false)
    private Workflow workflow;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "assigned_agent_id")
    private Agent assignedAgent;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String inputContext; // The prompt/instruction given to the agent

    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(name = "external_session_id")
    private String externalSessionId; // The OpenCode session ID

    @Builder.Default
    @Column(name = "retry_count")
    private Integer retryCount = 0;

    @Builder.Default
    @Column(name = "max_retries")
    private Integer maxRetries = 3;

    @Column(name = "last_retry_at")
    private Instant lastRetryAt;

    @Column(name = "error_details", columnDefinition = "TEXT")
    private String errorDetails; // Store error info for debugging

    @Builder.Default
    @Column(name = "last_message_count")
    private Integer lastMessageCount = 0;

    @Builder.Default
    @OneToMany(mappedBy = "task", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Artifact> outputArtifacts = new ArrayList<>();

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;

    public enum Status {
        PENDING, ASSIGNED, IN_PROGRESS, COMPLETED, FAILED
    }
}
