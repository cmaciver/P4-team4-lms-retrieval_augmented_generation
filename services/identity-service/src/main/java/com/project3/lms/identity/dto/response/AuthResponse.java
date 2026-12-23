package com.project3.lms.identity.dto.response;

import com.project3.lms.identity.domain.Role;
import lombok.Builder;
import lombok.Getter;

import java.util.Set;
import java.util.UUID;

@Getter @Builder
public class AuthResponse {
    private String accessToken;
    private String refreshToken;
    private String tokenType;
    private long expiresIn;
    private UserInfo user;

    @Getter @Builder
    public static class UserInfo {
        private UUID userId;
        private String email;
        private Set<Role.RoleName> roles;
    }
}