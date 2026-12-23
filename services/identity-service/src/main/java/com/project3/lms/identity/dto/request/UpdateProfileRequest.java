package com.project3.lms.identity.dto.request;

import jakarta.validation.constraints.Email;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class UpdateProfileRequest {
    private String fullName;
    @Email
    private String email;
}