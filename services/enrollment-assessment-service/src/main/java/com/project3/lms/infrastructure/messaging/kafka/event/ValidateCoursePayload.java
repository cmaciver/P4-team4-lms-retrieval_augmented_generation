package com.project3.lms.infrastructure.messaging.kafka.event;

import java.util.UUID;

public record ValidateCoursePayload(
        String sagaId,
        Long enrollmentId,
        Long courseId,
        UUID learnerId
) {
}