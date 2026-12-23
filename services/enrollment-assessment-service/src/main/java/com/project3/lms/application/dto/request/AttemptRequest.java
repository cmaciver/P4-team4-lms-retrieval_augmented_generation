package com.project3.lms.application.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** One answer per question. */
public record AttemptRequest(
        @NotEmpty(message = "Answer every question")
        @Valid
        List<SelectedOption> answers
) {

    public record SelectedOption(
            @NotNull(message = "questionId is required") Long questionId,
            @NotNull(message = "selectedOptionId is required") Long selectedOptionId
    ) {
    }
}
