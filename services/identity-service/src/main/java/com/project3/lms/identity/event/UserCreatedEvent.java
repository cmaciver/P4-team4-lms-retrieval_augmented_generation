package com.project3.lms.identity.event;

import com.project3.lms.identity.domain.Role;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Getter @Builder
public class UserCreatedEvent {
    private UUID userId;
    private String email;
    private String fullName;
    private Set<Role.RoleName> roles;
    private Instant occurredAt;
}