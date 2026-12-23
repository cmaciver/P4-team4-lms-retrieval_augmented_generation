package com.project3.lms.identity.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class ChangeStatusRequest {
    @NotNull
    private Boolean isActive;
}