package dev.norbu.orchestra.domain.repository;

import dev.norbu.orchestra.domain.model.Task;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TaskRepository extends JpaRepository<Task, UUID> {
    List<Task> findByStatus(Task.Status status);
    List<Task> findByWorkflowId(UUID workflowId);
}
