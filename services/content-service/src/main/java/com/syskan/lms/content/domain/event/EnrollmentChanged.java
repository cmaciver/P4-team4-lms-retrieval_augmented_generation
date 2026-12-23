package com.syskan.lms.content.domain.event;

import java.util.UUID;
import java.util.Objects;

/** Payload shared by every event on enrollment.events. reason is only set on EnrollmentRejected. */
public record EnrollmentChanged(Long enrollmentId, UUID learnerId, Long courseId, String reason) {

    public EnrollmentChanged {
        Objects.requireNonNull(enrollmentId, "enrollmentId is required");
        Objects.requireNonNull(learnerId, "learnerId is required");
        Objects.requireNonNull(courseId, "courseId is required");
    }
}
