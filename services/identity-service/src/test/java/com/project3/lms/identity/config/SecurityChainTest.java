package com.project3.lms.identity.config;

import com.project3.lms.identity.controller.AdminUserController;
import com.project3.lms.identity.dto.response.PageResponse;
import com.project3.lms.identity.security.CustomUserDetailsService;
import com.project3.lms.identity.security.JwtService;
import com.project3.lms.identity.service.UserService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminUserController.class)
@Import(SecurityConfig.class)
class SecurityChainTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean JwtService jwtService;
    @MockitoBean CustomUserDetailsService userDetails;
    @MockitoBean UserService userService;

    private final UUID adminId = UUID.randomUUID();

    private void tokenWithRole(String token, String role) {
        when(jwtService.parseToken(token)).thenReturn(Jwts.claims()
                .subject(adminId.toString()).add("roles", List.of(role)).build());
        when(userDetails.loadUserById(adminId)).thenReturn(
                User.withUsername(adminId.toString()).password("x").authorities("ROLE_" + role).build());
    }

    @Test
    void adminRoutesNeedALogin() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Basic abc")).andExpect(status().isForbidden());
    }

    @Test
    void aBrokenTokenIsIgnored() throws Exception {
        when(jwtService.parseToken("broken")).thenThrow(new IllegalArgumentException("bad"));

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer broken"))
                .andExpect(status().isForbidden());
    }

    @Test
    void learnersCannotListUsers() throws Exception {
        tokenWithRole("learner", "LEARNER");

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer learner"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminsCanListUsers() throws Exception {
        tokenWithRole("admin", "ADMIN");
        when(userService.listUsers(any(), any(), any())).thenReturn(
                PageResponse.<com.project3.lms.identity.dto.response.UserSummary>builder().content(List.of()).build());

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer admin"))
                .andExpect(status().isOk());
    }
}
