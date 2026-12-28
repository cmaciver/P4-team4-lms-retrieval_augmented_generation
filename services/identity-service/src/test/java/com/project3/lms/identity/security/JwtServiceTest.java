package com.project3.lms.identity.security;

import com.project3.lms.identity.domain.*;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class JwtServiceTest {

    private JwtService jwtService;
    private User user;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secret",
                "test-secret-test-secret-test-secret-test-secret-123456");
        ReflectionTestUtils.setField(jwtService, "expirationMs", 3600_000L);
        ReflectionTestUtils.setField(jwtService, "audience", "p4-rag-api");

        UUID userId = UUID.randomUUID();
        user = User.builder()
                .id(userId).email("alice@example.com")
                .passwordHash("h").fullName("Alice")
                .status(User.UserStatus.ACTIVE).build();
        Role role = Role.builder().id(UUID.randomUUID()).name(Role.RoleName.LEARNER).build();
        user.getUserRoles().add(UserRole.builder()
                .id(new UserRole.UserRoleId(userId, role.getId()))
                .user(user).role(role).build());
    }

    @Test
    void generateToken_shouldContainUserIdEmailNameAndRoles() {
        String token = jwtService.generateToken(user);
        Claims claims = jwtService.parseToken(token);

        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.get("email", String.class)).isEqualTo("alice@example.com");
        assertThat(claims.get("name", String.class)).isEqualTo("Alice");
        assertThat(claims.get("roles", java.util.List.class)).containsExactly("LEARNER");
    }

    @Test
    void generateToken_shouldNameTheRagApiAsAudience() {
        Claims claims = jwtService.parseToken(jwtService.generateToken(user));

        assertThat(claims.getAudience()).containsExactly("p4-rag-api");
    }

    @Test
    void parseToken_shouldRejectTamperedToken() {
        String token = jwtService.generateToken(user);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThatThrownBy(() -> jwtService.parseToken(tampered))
                .isInstanceOf(Exception.class);
    }

    @Test
    void expirationIsReportedInSeconds() {
        org.assertj.core.api.Assertions.assertThat(jwtService.getExpirationSeconds()).isEqualTo(3600);
    }
}
