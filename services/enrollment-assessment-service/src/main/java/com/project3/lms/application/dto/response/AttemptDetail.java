package com.project3.lms.application.dto.response;

import com.project3.lms.application.dto.response.AssessmentDetail.OptionDetail;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AttemptDetail(
        Long attemptId,
        Long assessmentId,
        String assessmentTitle,
        Long courseId,
        String courseTitle,
        UUID learnerId,
        String learnerName,
        BigDecimal score,
        boolean passed,
        BigDecimal passScore,
        int correctCount,
        int questionCount,
        Instant submittedAt,
        List<QuestionResult> questions
) {

    public record QuestionResult(
            Long questionId,
            String text,
            Long selectedOptionId,
            Long correctOptionId,
            boolean correct,
            List<OptionDetail> options
    ) {
    }
}
