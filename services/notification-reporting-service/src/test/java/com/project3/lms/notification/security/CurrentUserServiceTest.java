
package com.project3.lms.notification.security;

import com.project3.lms.notification.common.UnauthorizedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserServiceTest {

    private final CurrentUserService service = new CurrentUserService();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsTheAuthenticatedSubject() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject("user-1")
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt,
                        List.of(new SimpleGrantedAuthority("ROLE_LEARNER"))));

        assertThat(service.requireUserId()).isEqualTo("user-1");
    }

    @Test
    void noAuthenticationIsUnauthorized() {
        assertThatThrownBy(service::requireUserId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No authenticated JWT");
    }

    @Test
    void anonymousIsUnauthorized() {
        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken(
                        "key",
                        "anonymous",
                        List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

        assertThatThrownBy(service::requireUserId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No authenticated JWT");
    }

    @Test
    void nonJwtAuthenticationIsUnauthorized() {
        SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        "user-1",
                        "pw"));

        assertThatThrownBy(service::requireUserId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No authenticated JWT");
    }
}
