package com.project3.lms.identity.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class RefreshRequest {

    @NotBlank
    private String refreshToken;
}
