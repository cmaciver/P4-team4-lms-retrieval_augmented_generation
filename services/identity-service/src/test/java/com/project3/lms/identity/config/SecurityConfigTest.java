package com.project3.lms.identity.config;

import com.project3.lms.identity.security.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityConfigTest {

    private final SecurityConfig config =
            new SecurityConfig(mock(JwtAuthenticationFilter.class));

    @Test
    void passwordEncoder_shouldReturnBCrypt() {
        PasswordEncoder encoder = config.passwordEncoder();

        assertThat(encoder).isInstanceOf(BCryptPasswordEncoder.class);
        String hash = encoder.encode("secret123");
        assertThat(hash).startsWith("$2a$12$");
        assertThat(encoder.matches("secret123", hash)).isTrue();
        assertThat(encoder.matches("wrong", hash)).isFalse();
        assertThat(encoder.matches("secret123", new BCryptPasswordEncoder(10).encode("secret123"))).isTrue();
    }

    @Test
    void authenticationManager_shouldDelegateToConfiguration() throws Exception {
        AuthenticationManager delegate = mock(AuthenticationManager.class);
        AuthenticationConfiguration authConfig = mock(AuthenticationConfiguration.class);
        when(authConfig.getAuthenticationManager()).thenReturn(delegate);

        AuthenticationManager result = config.authenticationManager(authConfig);

        assertThat(result).isSameAs(delegate);
    }
}