package com.project3.lms.review.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewRequest(
        @NotNull(message = "Choose a star rating.")
        @Min(value = 1, message = "Give at least 1 star.")
        @Max(value = 5, message = "Give at most 5 stars.")
        Integer rating,

        @Size(max = 2000, message = "Keep the comment under 2000 characters.")
        String comment) {
}
