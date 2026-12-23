package com.project3.lms.catalog.api;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Missing fields stay unchanged. */
public record CourseUpdateRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "The title can't be empty.")
        @Size(max = 200, message = "Keep the title under 200 characters.")
        String title,

        @Pattern(regexp = "(?s).*\\S.*", message = "The description can't be empty.")
        @Size(max = 2000, message = "Keep the description under 2000 characters.")
        String description,

        @Size(max = 100, message = "Keep the category under 100 characters.")
        String category) {
}
