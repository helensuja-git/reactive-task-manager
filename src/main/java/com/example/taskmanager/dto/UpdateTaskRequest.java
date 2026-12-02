package com.example.taskmanager.dto;

import com.example.taskmanager.domain.TaskPriority;
import com.example.taskmanager.domain.TaskStatus;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record UpdateTaskRequest(
        @Size(max = 200) String title,
        @Size(max = 2000) String description,
        TaskPriority priority,
        TaskStatus status,
        Instant scheduledAt
) {}