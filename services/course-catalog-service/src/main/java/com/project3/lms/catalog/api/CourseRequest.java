package com.project3.lms.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CourseRequest(
        @NotBlank(message = "Enter a course title.")
        @Size(max = 200, message = "Keep the title under 200 characters.")
        String title,

        @NotBlank(message = "Describe what learners will get from the course.")
        @Size(max = 2000, message = "Keep the description under 2000 characters.")
        String description,

        @Size(max = 100, message = "Keep the category under 100 characters.")
        String category) {
}
