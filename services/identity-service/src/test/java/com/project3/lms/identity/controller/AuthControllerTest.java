package com.project3.lms.identity.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.dto.request.LoginRequest;
import com.project3.lms.identity.dto.request.RegisterRequest;
import com.project3.lms.identity.dto.response.AuthResponse;
import com.project3.lms.identity.dto.response.UserProfileResponse;
import com.project3.lms.identity.exception.AccountLockedException;
import com.project3.lms.identity.exception.EmailAlreadyExistsException;
import com.project3.lms.identity.exception.InvalidTokenException;
import com.project3.lms.identity.security.JwtAuthenticationFilter;
import com.project3.lms.identity.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
        controllers = AuthController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = JwtAuthenticationFilter.class
        )
)
@Import(SecurityTestConfig.class)
class AuthControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean AuthService authService;

    @Test
    void register_shouldReturn201() throws Exception {
        UserProfileResponse response = UserProfileResponse.builder()
                .userId(UUID.randomUUID())
                .email("alice@example.com")
                .fullName("Alice")
                .roles(Set.of(Role.RoleName.LEARNER))
                .isActive(true)
                .createdAt(Instant.now())
                .build();
        when(authService.register(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice@example.com", "password123",
                                        "Alice", Role.RoleName.LEARNER))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.roles[0]").value("LEARNER"));
    }

    @Test
    void register_withoutRole_shouldRegisterLearner() throws Exception {
        when(authService.register(argThat(req -> req.getRequestedRole() == Role.RoleName.LEARNER)))
                .thenReturn(UserProfileResponse.builder().email("bob@example.com").build());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bob@example.com\",\"password\":\"password123\",\"fullName\":\"Bob\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("bob@example.com"));
    }

    @Test
    void register_shouldReturn400ForInvalidBody() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void register_shouldExplainAShortPassword() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bob@example.com\",\"password\":\"short\",\"fullName\":\"Bob\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("password"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("Password must be at least 8 characters"));
    }

    @Test
    void register_shouldReturn409ForDuplicate() throws Exception {
        when(authService.register(any()))
                .thenThrow(new EmailAlreadyExistsException("alice@example.com"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("alice@example.com", "password123",
                                        "Alice", Role.RoleName.LEARNER))))
                .andExpect(status().isConflict());
    }

    @Test
    void login_shouldReturn200WithToken() throws Exception {
        AuthResponse response = AuthResponse.builder()
                .accessToken("jwt")
                .tokenType("Bearer")
                .expiresIn(3600)
                .user(AuthResponse.UserInfo.builder()
                        .userId(UUID.randomUUID())
                        .email("alice@example.com")
                        .roles(Set.of(Role.RoleName.LEARNER))
                        .build())
                .build();
        when(authService.login(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("alice@example.com", "password123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    void login_shouldReturn403ForInactiveAccount() throws Exception {
        when(authService.login(any())).thenThrow(new DisabledException("Account inactive"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("alice@example.com", "password123"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Account inactive"));
    }

    @Test
    void login_shouldReturn423WhenLocked() throws Exception {
        when(authService.login(any())).thenThrow(new AccountLockedException());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("alice@example.com", "password123"))))
                .andExpect(status().isLocked());
    }

    @Test
    void refresh_shouldReturnNewTokens() throws Exception {
        when(authService.refresh("old")).thenReturn(AuthResponse.builder()
                .accessToken("jwt").refreshToken("new").tokenType("Bearer").expiresIn(900).build());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"old\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").value("new"));
    }

    @Test
    void refresh_shouldReturn401ForABadToken() throws Exception {
        when(authService.refresh("bad")).thenThrow(new InvalidTokenException());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"bad\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_needsAToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}
