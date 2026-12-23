package com.project3.lms.application.dto.response;

import com.project3.lms.domain.AssessmentStatus;

import java.math.BigDecimal;
import java.util.List;

/** "correct" on each option is only filled in for the course's trainer or an admin. */
public record AssessmentDetail(
        Long assessmentId,
        Long courseId,
        String courseTitle,
        Long moduleId,
        String title,
        String description,
        BigDecimal passScore,
        AssessmentStatus status,
        Integer maxAttempts,
        Integer attemptsLeft,
        List<QuestionDetail> questions
) {

    public record QuestionDetail(
            Long questionId,
            String text,
            Integer sequenceNo,
            List<OptionDetail> options,
            String source
    ) {
    }

    public record OptionDetail(Long optionId, String text, Boolean correct) {
    }
}
