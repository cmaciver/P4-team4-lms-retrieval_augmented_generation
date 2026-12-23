package com.project3.lms.application.dto.response;

import com.project3.lms.domain.EnrollmentStatus;

import java.time.Instant;
import java.util.UUID;

public record CourseLearner(
        Long enrollmentId,
        UUID learnerId,
        String learnerName,
        String email,
        EnrollmentStatus status,
        Instant enrolledAt,
        Instant completedAt,
        int progressPercent
) {
}
