package com.project3.lms.infrastructure.messaging.kafka.event;

public record CourseValidatedPayload(
        String sagaId,
        Long enrollmentId,
        Long courseId,
        String reason
) {
}