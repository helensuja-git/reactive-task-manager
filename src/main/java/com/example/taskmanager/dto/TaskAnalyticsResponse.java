package com.example.taskmanager.dto;

import com.example.taskmanager.domain.TaskPriority;
import com.example.taskmanager.domain.TaskStatus;

import java.util.Map;

public record TaskAnalyticsResponse(
        long totalTasks,
        double completionRatePercent,
        Map<TaskStatus, Long> countByStatus,
        Map<TaskPriority, Long> countByPriority
) {}