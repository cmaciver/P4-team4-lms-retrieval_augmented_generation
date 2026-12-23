package com.project3.lms.infrastructure.messaging.kafka.event;

import java.util.UUID;

/** Payload of AssessmentGraded on assessment.events. */
public record AssessmentGradedPayload(
        Long attemptId,
        Long assessmentId,
        String assessmentTitle,
        UUID learnerId,
        Long courseId,
        String score,
        boolean passed
) {
}
