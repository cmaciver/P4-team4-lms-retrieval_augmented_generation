package com.project3.lms.application.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record AttemptSummary(
        Long attemptId,
        Long assessmentId,
        String assessmentTitle,
        BigDecimal score,
        boolean passed,
        Instant submittedAt,
        boolean best
) {
}
