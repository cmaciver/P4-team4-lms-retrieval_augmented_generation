package com.project3.lms.identity.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.dto.request.ChangePasswordRequest;
import com.project3.lms.identity.dto.request.UpdateProfileRequest;
import com.project3.lms.identity.dto.response.UserProfileResponse;
import com.project3.lms.identity.exception.BadCredentialsException;
import com.project3.lms.identity.exception.EmailAlreadyExistsException;
import com.project3.lms.identity.exception.UserNotFoundException;
import com.project3.lms.identity.security.JwtAuthenticationFilter;
import com.project3.lms.identity.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
        controllers = UserController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = JwtAuthenticationFilter.class
        )
)
@Import(SecurityTestConfig.class)
class UserControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean UserService userService;

    private UserProfileResponse profile(UUID id) {
        return UserProfileResponse.builder()
                .userId(id)
                .email("alice@example.com")
                .fullName("Alice")
                .roles(Set.of(Role.RoleName.LEARNER))
                .isActive(true)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void me_shouldReturnProfile() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(userService.getById(id)).thenReturn(profile(id));

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(id.toString()))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.roles[0]").value("LEARNER"));
    }

    @Test
    void me_shouldReturn401WhenUnauthenticated() throws Exception {
        // SecurityTestConfig permits all, so this validates the controller's
        // currentUserId() guard when no principal is present.
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void me_shouldReturn404WhenUserMissing() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(userService.getById(id)).thenThrow(new UserNotFoundException(id));

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void updateMe_shouldReturnUpdatedProfile() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UserProfileResponse updated = UserProfileResponse.builder()
                .userId(id).email("new@example.com").fullName("New Name")
                .roles(Set.of(Role.RoleName.LEARNER)).isActive(true)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();
        when(userService.updateProfile(eq(id), any(UpdateProfileRequest.class)))
                .thenReturn(updated);

        mockMvc.perform(put("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProfileRequest("New Name","new@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("new@example.com"))
                .andExpect(jsonPath("$.fullName").value("New Name"));
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void updateMe_shouldReturn409OnDuplicateEmail() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(userService.updateProfile(eq(id), any()))
                .thenThrow(new EmailAlreadyExistsException("taken@example.com"));

        mockMvc.perform(put("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UpdateProfileRequest(null, "taken@example.com"))))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void changePassword_shouldReturn204() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        doNothing().when(userService).changePassword(eq(id), any(ChangePasswordRequest.class));

        mockMvc.perform(patch("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest("oldpass123", "newpass123"))))
                .andExpect(status().isNoContent());
        verify(userService).changePassword(eq(id), any(ChangePasswordRequest.class));
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void changePassword_shouldReturn401OnWrongCurrentPassword() throws Exception {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        doThrow(new BadCredentialsException())
                .when(userService).changePassword(eq(id), any(ChangePasswordRequest.class));

        mockMvc.perform(patch("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest("wrong", "newpass123"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "11111111-1111-1111-1111-111111111111")
    void changePassword_shouldReturn400ForShortNewPassword() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChangePasswordRequest("oldpass123", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("Password must be at least 8 characters"));
    }

    @Test
    void me_withoutALoginIs401() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
    }
}
