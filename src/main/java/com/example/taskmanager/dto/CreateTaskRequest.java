package com.example.taskmanager.dto;

import com.example.taskmanager.domain.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateTaskRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 2000) String description,
        TaskPriority priority,
        Instant scheduledAt
) {
    public CreateTaskRequest {
        title = title != null ? title.trim() : null;
        description = description != null ? description.trim() : "";
        priority = priority != null ? priority : TaskPriority.MEDIUM;
    }
}