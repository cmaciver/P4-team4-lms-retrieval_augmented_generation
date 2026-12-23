package com.project3.lms.identity.integration;

import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.dto.request.LoginRequest;
import com.project3.lms.identity.dto.request.RegisterRequest;
import com.project3.lms.identity.dto.response.AuthResponse;
import com.project3.lms.identity.dto.response.UserProfileResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@EmbeddedKafka(topics = "identity.user.events", bootstrapServersProperty = "spring.kafka.producer.bootstrap-servers")
class IdentityIntegrationTest {

    @Container
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("identity_db")
            .withUsername("test").withPassword("test");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", mysql::getJdbcUrl);
        r.add("spring.datasource.username", mysql::getUsername);
        r.add("spring.datasource.password", mysql::getPassword);
        r.add("spring.kafka.listener.auto-startup", () -> "false");
        r.add("spring.cloud.discovery.enabled", () -> "false");
        r.add("eureka.client.enabled", () -> "false");
    }

    @Autowired TestRestTemplate rest;

    @Test
    void registerThenLogin() {
        RegisterRequest register = new RegisterRequest(
                "alice@example.com", "password123", "Alice", Role.RoleName.LEARNER);
        ResponseEntity<UserProfileResponse> reg =
                rest.postForEntity("/api/v1/auth/register", register, UserProfileResponse.class);

        assertThat(reg.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(reg.getBody().getEmail()).isEqualTo("alice@example.com");

        ResponseEntity<AuthResponse> login = rest.postForEntity(
                "/api/v1/auth/login",
                new LoginRequest("alice@example.com", "password123"),
                AuthResponse.class);

        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(login.getBody().getAccessToken()).isNotBlank();
    }

    @Test
    void registerDuplicateShouldReturn409() {
        RegisterRequest req = new RegisterRequest(
                "dup@example.com", "password123", "Dup", Role.RoleName.LEARNER);
        rest.postForEntity("/api/v1/auth/register", req, UserProfileResponse.class);
        ResponseEntity<String> second =
                rest.postForEntity("/api/v1/auth/register", req, String.class);

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }
}