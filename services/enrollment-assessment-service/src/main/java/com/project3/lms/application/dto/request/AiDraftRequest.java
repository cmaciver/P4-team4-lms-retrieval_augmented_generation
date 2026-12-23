package com.project3.lms.application.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AiDraftRequest(
        @NotNull(message = "Pick the lesson to draft from") Long lessonId,
        @Min(1) @Max(10) Integer count
) {

    public int countOrDefault() {
        return count == null ? 5 : count;
    }
}
