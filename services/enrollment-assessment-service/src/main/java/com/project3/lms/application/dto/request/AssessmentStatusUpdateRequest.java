package com.project3.lms.application.dto.request;

import com.project3.lms.domain.AssessmentStatus;

import jakarta.validation.constraints.NotNull;

public record AssessmentStatusUpdateRequest(
        @NotNull AssessmentStatus status
) {
}