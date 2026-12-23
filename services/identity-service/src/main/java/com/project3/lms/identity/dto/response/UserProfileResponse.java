package com.project3.lms.identity.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.domain.User;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Getter @Builder
public class UserProfileResponse {
    private UUID userId;
    private String email;
    private String fullName;
    private Set<Role.RoleName> roles;
    @JsonProperty("isActive")   // Lombok's getter alone would name it "active"
    private boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;

    public static UserProfileResponse from(User user) {
        return UserProfileResponse.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .roles(user.getUserRoles().stream()
                        .map(ur -> ur.getRole().getName())
                        .collect(Collectors.toSet()))
                .isActive(user.getStatus() == User.UserStatus.ACTIVE)
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}