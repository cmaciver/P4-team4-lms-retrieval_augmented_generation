package com.project3.lms.application.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** How many attempts each learner gets; null means unlimited. */
public record AttemptLimitRequest(
        @Min(value = 1, message = "Attempts allowed must be at least 1")
        @Max(value = 100, message = "Attempts allowed must be 100 or fewer")
        Integer maxAttempts
) {
}
