package com.project3.lms.identity.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.dto.request.AssignRoleRequest;
import com.project3.lms.identity.dto.request.ChangeStatusRequest;
import com.project3.lms.identity.dto.response.UserSummary;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
        controllers = AdminUserController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = JwtAuthenticationFilter.class
        )
)
@Import(SecurityTestConfig.class)
class AdminUserControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean UserService userService;

    @Test
    @WithMockUser(roles = "LEARNER")
    void learner_shouldGet403OnAdminEndpoint() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/users/{id}/roles", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AssignRoleRequest(Role.RoleName.TRAINER))))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "22222222-2222-2222-2222-222222222222", roles = "ADMIN")
    void admin_shouldAssignRole() throws Exception {
        UUID userId = UUID.randomUUID();
        UserSummary summary = UserSummary.builder()
                .userId(userId).email("bob@example.com").fullName("Bob")
                .roles(Set.of(Role.RoleName.TRAINER)).isActive(true)
                .createdAt(Instant.now()).build();
        when(userService.assignRole(eq(userId), eq(Role.RoleName.TRAINER)))
                .thenReturn(summary);

        mockMvc.perform(patch("/api/v1/admin/users/{id}/roles", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AssignRoleRequest(Role.RoleName.TRAINER))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("TRAINER"));
    }

    @Test
    @WithMockUser(username = "22222222-2222-2222-2222-222222222222", roles = "ADMIN")
    void admin_shouldRemoveRole() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID adminId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        when(userService.removeRole(userId, Role.RoleName.TRAINER, adminId))
                .thenReturn(UserSummary.builder().userId(userId).roles(Set.of(Role.RoleName.LEARNER)).isActive(true).build());

        mockMvc.perform(delete("/api/v1/admin/users/{id}/roles/{role}", userId, "TRAINER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("LEARNER"));
        mockMvc.perform(delete("/api/v1/admin/users/{id}/roles/{role}", userId, "WIZARD"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "LEARNER")
    void learner_cannotRemoveRoles() throws Exception {
        mockMvc.perform(delete("/api/v1/admin/users/{id}/roles/{role}", UUID.randomUUID(), "TRAINER"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "22222222-2222-2222-2222-222222222222", roles = "ADMIN")
    void admin_shouldChangeStatus() throws Exception {
        UUID userId = UUID.randomUUID();
        when(userService.changeStatus(eq(userId), eq(false), any()))
                .thenReturn(UserSummary.builder()
                        .userId(userId).isActive(false).roles(Set.of()).build());

        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangeStatusRequest(false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    @WithMockUser(username = "22222222-2222-2222-2222-222222222222", roles = "ADMIN")
    void errorsMapToTheRightStatus() throws Exception {
        UUID userId = UUID.randomUUID();
        when(userService.assignRole(eq(userId), eq(Role.RoleName.TRAINER)))
                .thenThrow(new com.project3.lms.identity.exception.RoleAlreadyAssignedException(Role.RoleName.TRAINER));
        when(userService.changeStatus(eq(userId), eq(false), any()))
                .thenThrow(new com.project3.lms.identity.exception.InvalidOperationException("Cannot change your own status"));
        when(userService.changeStatus(eq(userId), eq(true), any())).thenThrow(new IllegalStateException("boom"));

        mockMvc.perform(patch("/api/v1/admin/users/{id}/roles", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignRoleRequest(Role.RoleName.TRAINER))))
                .andExpect(status().isConflict());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":false}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":true}"))
                .andExpect(status().isInternalServerError());
    }

    @Test
    @WithMockUser(username = "22222222-2222-2222-2222-222222222222", roles = "ADMIN")
    void badInputIsAClientErrorNotAServerError() throws Exception {
        UUID userId = UUID.randomUUID();
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", userId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"isActive\":"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", "not-a-uuid")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"isActive\":false}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/admin/users/{id}/roles", userId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"WIZARD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request has a value that could not be read"));
        mockMvc.perform(get("/api/v1/admin/nope"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/admin/users"))
                .andExpect(status().isMethodNotAllowed());
    }
}
