package com.example.taskmanager.service;

import com.example.taskmanager.domain.Task;
import com.example.taskmanager.domain.TaskStatus;
import com.example.taskmanager.repository.TaskRepository;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class TaskSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(TaskSchedulerService.class);

    private final TaskRepository repository;
    private final TaskService taskService;
    private final Clock clock;
    private final Duration pollInterval;
    private final int maxConcurrency;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private Disposable subscription;

    public TaskSchedulerService(
            TaskRepository repository,
            TaskService taskService,
            Clock clock,
            @Value("${app.scheduler.poll-interval-ms:5000}") long pollIntervalMs,
            @Value("${app.scheduler.max-concurrency:8}") int maxConcurrency
    ) {
        this.repository = repository;
        this.taskService = taskService;
        this.clock = clock;
        this.pollInterval = Duration.ofMillis(pollIntervalMs);
        this.maxConcurrency = maxConcurrency;
    }

    @PostConstruct
    public void start() {
        this.subscription = Flux.interval(pollInterval)
                .filter(tick -> running.compareAndSet(false, true))
                .flatMap(tick -> dispatchDueTasks()
                        .doFinally(sig -> running.set(false)))
                .onErrorContinue((err, obj) -> log.error("Scheduler tick error", err))
                .subscribe();
    }

    @PreDestroy
    public void stop() {
        if (subscription != null && !subscription.isDisposed()) {
            subscription.dispose();
        }
    }

    public Flux<Task> dispatchDueTasks() {
        Instant now = Instant.now(clock);
        return repository.findDueTasks(TaskStatus.SCHEDULED, now, maxConcurrency * 2)
                .flatMap(this::claimAndExecute, maxConcurrency);
    }

    private Mono<Task> claimAndExecute(Task task) {
        return repository.save(task.withStatus(TaskStatus.RUNNING, Instant.now(clock)))
                .doOnSuccess(taskService::publishEvent)
                .flatMap(this::executeWorkload)
                .flatMap(runningTask -> repository.save(runningTask.withStatus(TaskStatus.COMPLETED, Instant.now(clock))))
                .doOnSuccess(taskService::publishEvent)
                .onErrorResume(OptimisticLockingFailureException.class, ex -> {
                    log.debug("Task {} already claimed by another worker", task.id());
                    return Mono.empty();
                })
                .onErrorResume(ex -> {
                    log.error("Execution failed for task {}", task.id(), ex);
                    return repository.findById(task.id())
                            .flatMap(latest -> repository.save(latest.withStatus(TaskStatus.FAILED, Instant.now(clock))))
                            .doOnSuccess(taskService::publishEvent);
                });
    }

    private Mono<Task> executeWorkload(Task task) {
        return Mono.fromCallable(() -> {
            log.info("Executing scheduled task '{}' [id={}, owner={}]", task.title(), task.id(), task.owner());
            return task;
        }).subscribeOn(Schedulers.boundedElastic());
    }
}