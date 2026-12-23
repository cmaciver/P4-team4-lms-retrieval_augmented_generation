package com.project3.lms.identity.dto.request;

import com.project3.lms.identity.domain.Role;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class AssignRoleRequest {
    @NotNull
    private Role.RoleName role;
}