package com.project3.lms.application.dto.response;

import com.project3.lms.domain.AssessmentStatus;

import java.math.BigDecimal;

/** attemptCount, bestScore, passed and attemptsLeft are the caller's own. */
public record AssessmentSummary(
        Long assessmentId,
        String title,
        String description,
        Long moduleId,
        BigDecimal passScore,
        int questionCount,
        AssessmentStatus status,
        int attemptCount,
        BigDecimal bestScore,
        boolean passed,
        Integer maxAttempts,
        Integer attemptsLeft
) {
}
