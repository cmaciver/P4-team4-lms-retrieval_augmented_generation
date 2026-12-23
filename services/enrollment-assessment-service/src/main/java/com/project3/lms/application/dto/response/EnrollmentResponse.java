
package com.project3.lms.application.dto.response;

import java.util.UUID;
import java.time.LocalDateTime;

import com.project3.lms.domain.EnrollmentStatus;

public record EnrollmentResponse(

        Long enrollmentId,
        UUID userId,
        Long courseId,
        EnrollmentStatus status,
        LocalDateTime enrolledAt,
        LocalDateTime completedAt

) {
}
