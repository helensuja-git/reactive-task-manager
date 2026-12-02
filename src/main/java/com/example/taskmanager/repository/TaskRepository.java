package com.example.taskmanager.repository;

import com.example.taskmanager.domain.Task;
import com.example.taskmanager.domain.TaskStatus;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

public interface TaskRepository extends ReactiveCrudRepository<Task, UUID> {

    Flux<Task> findByOwner(String owner);

    Mono<Task> findByIdAndOwner(UUID id, String owner);

    @Query("SELECT * FROM tasks WHERE status = :status AND scheduled_at <= :cutoff ORDER BY scheduled_at ASC LIMIT :limit")
    Flux<Task> findDueTasks(TaskStatus status, Instant cutoff, int limit);
}