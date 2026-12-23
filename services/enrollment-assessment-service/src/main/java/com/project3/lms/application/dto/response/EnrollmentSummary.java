package com.project3.lms.application.dto.response;

import com.project3.lms.domain.EnrollmentStatus;

import java.time.Instant;

public record EnrollmentSummary(
        Long enrollmentId,
        Long courseId,
        String courseTitle,
        EnrollmentStatus status,
        Instant enrolledAt,
        Instant completedAt,
        int progressPercent
) {
}
