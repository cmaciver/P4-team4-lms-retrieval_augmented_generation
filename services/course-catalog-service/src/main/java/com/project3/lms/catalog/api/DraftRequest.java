package com.project3.lms.catalog.api;

import jakarta.validation.constraints.Size;

public record DraftRequest(
        @Size(max = 2000, message = "Keep the notes under 2000 characters.")
        String notes) {
}
