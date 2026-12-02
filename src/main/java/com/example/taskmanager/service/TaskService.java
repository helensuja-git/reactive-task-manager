package com.example.taskmanager.service;

import com.example.taskmanager.domain.Task;
import com.example.taskmanager.domain.TaskPriority;
import com.example.taskmanager.domain.TaskStatus;
import com.example.taskmanager.dto.CreateTaskRequest;
import com.example.taskmanager.dto.PageResponse;
import com.example.taskmanager.dto.TaskAnalyticsResponse;
import com.example.taskmanager.dto.UpdateTaskRequest;
import com.example.taskmanager.repository.TaskRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
public class TaskService {

    private final TaskRepository repository;
    private final Clock clock;
    private final Sinks.Many<Task> eventSink = Sinks.many().multicast().onBackpressureBuffer(256, false);

    public TaskService(TaskRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public Mono<Task> createTask(String owner, CreateTaskRequest req) {
        Instant now = Instant.now(clock);
        TaskStatus initialStatus = (req.scheduledAt() != null && req.scheduledAt().isAfter(now))
                ? TaskStatus.SCHEDULED
                : TaskStatus.PENDING;

        Task task = new Task(
                null,
                owner,
                req.title(),
                req.description(),
                initialStatus,
                req.priority(),
                req.scheduledAt(),
                now,
                now,
                null
        );

        return repository.save(task)
                .doOnSuccess(this::publishEvent);
    }

    public Mono<Task> getTask(String owner, UUID id) {
        return repository.findByIdAndOwner(id, owner)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found")));
    }

    public Mono<PageResponse<Task>> listTasks(String owner, TaskStatus status, TaskPriority priority, int page, int size) {
        Predicate<Task> statusFilter = t -> status == null || t.status() == status;
        Predicate<Task> priorityFilter = t -> priority == null || t.priority() == priority;

        Comparator<Task> byPriorityThenCreated = Comparator
                .comparingInt((Task t) -> t.priority().weight()).reversed()
                .thenComparing(Task::createdAt, Comparator.reverseOrder());

        return repository.findByOwner(owner)
                .filter(statusFilter.and(priorityFilter))
                .collectSortedList(byPriorityThenCreated)
                .map(sorted -> PageResponse.of(sorted, page, size));
    }

    public Mono<Task> updateTask(String owner, UUID id, UpdateTaskRequest req) {
        return getTask(owner, id)
                .map(existing -> existing.withUpdates(
                        req.title(),
                        req.description(),
                        req.priority(),
                        req.status(),
                        req.scheduledAt(),
                        Instant.now(clock)
                ))
                .flatMap(repository::save)
                .doOnSuccess(this::publishEvent);
    }

    public Mono<Void> deleteTask(String owner, UUID id) {
        return getTask(owner, id)
                .flatMap(repository::delete);
    }

    public Mono<TaskAnalyticsResponse> getAnalytics(String owner) {
        return repository.findByOwner(owner)
                .collectList()
                .map(tasks -> {
                    long total = tasks.size();
                    long completed = tasks.stream()
                            .filter(t -> t.status() == TaskStatus.COMPLETED)
                            .count();

                    Map<TaskStatus, Long> byStatus = tasks.stream()
                            .collect(Collectors.groupingBy(
                                    Task::status,
                                    () -> new EnumMap<>(TaskStatus.class),
                                    Collectors.counting()
                            ));

                    Map<TaskPriority, Long> byPriority = tasks.stream()
                            .collect(Collectors.groupingBy(
                                    Task::priority,
                                    () -> new EnumMap<>(TaskPriority.class),
                                    Collectors.counting()
                            ));

                    double rate = total == 0 ? 0.0 : (completed * 100.0) / total;
                    return new TaskAnalyticsResponse(total, Math.round(rate * 100.0) / 100.0, byStatus, byPriority);
                });
    }

    public Flux<Task> streamOwnerEvents(String owner) {
        return eventSink.asFlux()
                .filter(task -> task.owner().equals(owner));
    }

    public void publishEvent(Task task) {
        if (task != null) {
            eventSink.tryEmitNext(task);
        }
    }
}