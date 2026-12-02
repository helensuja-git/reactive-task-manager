package com.example.taskmanager;

import com.example.taskmanager.domain.Task;
import com.example.taskmanager.domain.TaskPriority;
import com.example.taskmanager.domain.TaskStatus;
import com.example.taskmanager.dto.CreateTaskRequest;
import com.example.taskmanager.repository.TaskRepository;
import com.example.taskmanager.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository repository;

    private TaskService service;
    private final Instant fixedNow = Instant.parse("2026-12-02T12:00:00Z");

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);
        service = new TaskService(repository, fixedClock);
    }

    @Test
    void createFutureTaskSetsStatusToScheduled() {
        Instant future = fixedNow.plusSeconds(3600);
        var req = new CreateTaskRequest("  Deploy Release  ", "Prod rollout", TaskPriority.HIGH, future);

        when(repository.save(any(Task.class))).thenAnswer(inv -> {
            Task t = inv.getArgument(0);
            return Mono.just(new Task(UUID.randomUUID(), t.owner(), t.title(), t.description(),
                    t.status(), t.priority(), t.scheduledAt(), t.createdAt(), t.updatedAt(), 1L));
        });

        StepVerifier.create(service.createTask("alice", req))
                .assertNext(saved -> {
                    assertThat(saved.title()).isEqualTo("Deploy Release");
                    assertThat(saved.status()).isEqualTo(TaskStatus.SCHEDULED);
                    assertThat(saved.priority()).isEqualTo(TaskPriority.HIGH);
                })
                .verifyComplete();
    }

    @Test
    void analyticsAggregatesStatusesAndPrioritiesAccurately() {
        Task t1 = new Task(UUID.randomUUID(), "alice", "T1", "", TaskStatus.COMPLETED, TaskPriority.HIGH, null, fixedNow, fixedNow, 1L);
        Task t2 = new Task(UUID.randomUUID(), "alice", "T2", "", TaskStatus.PENDING, TaskPriority.LOW, null, fixedNow, fixedNow, 1L);

        when(repository.findByOwner("alice")).thenReturn(Flux.just(t1, t2));

        StepVerifier.create(service.getAnalytics("alice"))
                .assertNext(stats -> {
                    assertThat(stats.totalTasks()).isEqualTo(2);
                    assertThat(stats.completionRatePercent()).isEqualTo(50.0);
                    assertThat(stats.countByStatus()).containsEntry(TaskStatus.COMPLETED, 1L);
                    assertThat(stats.countByPriority()).containsEntry(TaskPriority.HIGH, 1L);
                })
                .verifyComplete();
    }
}