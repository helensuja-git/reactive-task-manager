package com.example.taskmanager;

import com.example.taskmanager.domain.Task;
import com.example.taskmanager.domain.TaskPriority;
import com.example.taskmanager.dto.CreateTaskRequest;
import com.example.taskmanager.web.AuthController.LoginRequest;
import com.example.taskmanager.web.AuthController.TokenResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class TaskControllerIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    private String loginAndGetToken(String username, String password) {
        TokenResponse response = webTestClient.post()
                .uri("/api/auth/login")
                .bodyValue(new LoginRequest(username, password))
                .exchange()
                .expectStatus().isOk()
                .expectBody(TokenResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(response).isNotNull();
        return response.accessToken();
    }

    @Test
    void endToEndAuthenticatedTaskFlowAndUserIsolation() {
        String aliceToken = loginAndGetToken("alice", "alice123");
        String adminToken = loginAndGetToken("admin", "admin123");

        Task created = webTestClient.post()
                .uri("/api/tasks")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                .bodyValue(new CreateTaskRequest("Benchmark G1GC", "Run load tests", TaskPriority.CRITICAL, null))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(Task.class)
                .returnResult()
                .getResponseBody();

        assertThat(created).isNotNull();
        assertThat(created.owner()).isEqualTo("alice");

        webTestClient.get()
                .uri("/api/tasks/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .exchange()
                .expectStatus().isNotFound();

        webTestClient.get()
                .uri("/api/tasks/{id}", created.id())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Benchmark G1GC");
    }
}