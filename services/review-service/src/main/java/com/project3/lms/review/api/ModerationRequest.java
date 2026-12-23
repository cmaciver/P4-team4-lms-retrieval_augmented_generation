package com.project3.lms.review.api;

import com.project3.lms.review.domain.ModerationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ModerationRequest(
        @NotNull(message = "Choose APPROVED or REJECTED.") Decision decision,
        @Size(max = 500, message = "Keep the reason under 500 characters.") String reason) {

    public enum Decision {
        APPROVED, REJECTED;

        public ModerationStatus status() {
            return ModerationStatus.valueOf(name());
        }
    }
}
