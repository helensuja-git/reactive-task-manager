package com.example.taskmanager.web;

import com.example.taskmanager.domain.Task;
import com.example.taskmanager.domain.TaskPriority;
import com.example.taskmanager.domain.TaskStatus;
import com.example.taskmanager.dto.CreateTaskRequest;
import com.example.taskmanager.dto.PageResponse;
import com.example.taskmanager.dto.TaskAnalyticsResponse;
import com.example.taskmanager.dto.UpdateTaskRequest;
import com.example.taskmanager.service.TaskSchedulerService;
import com.example.taskmanager.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;
    private final TaskSchedulerService schedulerService;

    public TaskController(TaskService taskService, TaskSchedulerService schedulerService) {
        this.taskService = taskService;
        this.schedulerService = schedulerService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Task> create(Authentication auth, @Valid @RequestBody CreateTaskRequest request) {
        return taskService.createTask(auth.getName(), request);
    }

    @GetMapping("/{id}")
    public Mono<Task> getOne(Authentication auth, @PathVariable UUID id) {
        return taskService.getTask(auth.getName(), id);
    }

    @GetMapping
    public Mono<PageResponse<Task>> list(
            Authentication auth,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return taskService.listTasks(auth.getName(), status, priority, page, size);
    }

    @PatchMapping("/{id}")
    public Mono<Task> update(
            Authentication auth,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTaskRequest request
    ) {
        return taskService.updateTask(auth.getName(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(Authentication auth, @PathVariable UUID id) {
        return taskService.deleteTask(auth.getName(), id);
    }

    @GetMapping("/analytics")
    public Mono<TaskAnalyticsResponse> analytics(Authentication auth) {
        return taskService.getAnalytics(auth.getName());
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Task>> streamUpdates(Authentication auth) {
        Flux<ServerSentEvent<Task>> events = taskService.streamOwnerEvents(auth.getName())
                .map(task -> ServerSentEvent.<Task>builder()
                        .id(task.id().toString())
                        .event("task-update")
                        .data(task)
                        .build());

        Flux<ServerSentEvent<Task>> heartbeat = Flux.interval(Duration.ofSeconds(15))
                .map(seq -> ServerSentEvent.<Task>builder().comment("keepalive").build());

        return Flux.merge(events, heartbeat);
    }

    @PostMapping("/dispatch-due")
    @PreAuthorize("hasRole('ADMIN')")
    public Flux<Task> triggerSchedulerNow() {
        return schedulerService.dispatchDueTasks();
    }
}