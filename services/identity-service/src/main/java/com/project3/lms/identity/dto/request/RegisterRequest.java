package com.project3.lms.identity.dto.request;

import com.project3.lms.identity.domain.Role;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class RegisterRequest {

    @NotBlank @Email
    private String email;

    @NotBlank @Size(min = 8, message = "Password must be at least 8 characters")
    private String password;

    @NotBlank
    private String fullName;

    @NotNull
    private Role.RoleName requestedRole = Role.RoleName.LEARNER;
}