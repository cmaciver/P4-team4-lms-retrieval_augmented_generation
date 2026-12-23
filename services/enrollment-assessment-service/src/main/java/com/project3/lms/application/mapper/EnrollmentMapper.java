
package com.project3.lms.application.mapper;

import org.springframework.stereotype.Component;

import com.project3.lms.application.dto.response.EnrollmentResponse;
import com.project3.lms.domain.Enrollment;

@Component
public class EnrollmentMapper {

    public EnrollmentResponse toResponse(Enrollment enrollment) {
        if (enrollment == null) {
            return null;
        }

        return new EnrollmentResponse(
                enrollment.getEnrollmentId(),
                enrollment.getUserId(),
                enrollment.getCourseId(),
                enrollment.getStatus(),
                enrollment.getEnrolledAt(),
                enrollment.getCompletedAt()
        );
    }
}
