package com.project3.lms.application.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** No assessmentId creates an assessment; with one, it replaces that assessment. */
public record AssessmentRequest(
        Long assessmentId,
        @NotNull(message = "Choose a module")
        Long moduleId,
        @NotBlank(message = "Title is required")
        @Size(max = 200, message = "Title must be 200 characters or fewer")
        String title,
        @Size(max = 2000, message = "Description must be 2000 characters or fewer")
        String description,
        @NotNull(message = "Pass score is required")
        @Min(value = 0, message = "Pass score must be 0-100")
        @Max(value = 100, message = "Pass score must be 0-100")
        Integer passScore,
        Boolean published, // default true: learners can take it straight away
        @NotEmpty(message = "Add at least one question")
        @Valid
        List<QuestionRequest> questions
) {

    public record QuestionRequest(
            @NotBlank(message = "Question text is required")
            @Size(max = 500, message = "Question text must be 500 characters or fewer")
            String text,
            @NotNull(message = "Each question needs at least two options")
            @Size(min = 2, message = "Each question needs at least two options")
            @Valid
            List<OptionRequest> options
    ) {
    }

    public record OptionRequest(
            @NotBlank(message = "Option text is required")
            @Size(max = 100, message = "Option text must be 100 characters or fewer")
            String text,
            boolean correct
    ) {
    }
}
