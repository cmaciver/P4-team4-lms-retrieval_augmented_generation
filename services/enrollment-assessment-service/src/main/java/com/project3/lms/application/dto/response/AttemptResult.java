package com.project3.lms.application.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

public record AttemptResult(
        Long attemptId,
        Long assessmentId,
        BigDecimal score,
        boolean passed,
        BigDecimal passScore,
        int correctCount,
        int questionCount,
        Instant submittedAt,
        boolean courseCompleted
) {
}
