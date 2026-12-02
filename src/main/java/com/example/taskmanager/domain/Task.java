package com.example.taskmanager.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("tasks")
public record Task(
        @Id UUID id,
        String owner,
        String title,
        String description,
        TaskStatus status,
        TaskPriority priority,
        Instant scheduledAt,
        Instant createdAt,
        Instant updatedAt,
        @Version Long version
) {
    public Task withStatus(TaskStatus nextStatus, Instant now) {
        return new Task(id, owner, title, description, nextStatus, priority, scheduledAt, createdAt, now, version);
    }

    public Task withUpdates(
            String newTitle,
            String newDescription,
            TaskPriority newPriority,
            TaskStatus newStatus,
            Instant newScheduledAt,
            Instant now
    ) {
        return new Task(
                id,
                owner,
                newTitle != null ? newTitle.trim() : title,
                newDescription != null ? newDescription.trim() : description,
                newStatus != null ? newStatus : status,
                newPriority != null ? newPriority : priority,
                newScheduledAt != null ? newScheduledAt : scheduledAt,
                createdAt,
                now,
                version
        );
    }
}