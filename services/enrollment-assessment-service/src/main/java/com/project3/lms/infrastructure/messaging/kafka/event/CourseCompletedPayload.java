package com.project3.lms.infrastructure.messaging.kafka.event;

import java.util.UUID;

/** CourseCompleted on progress.events, sent by content-service. */
public record CourseCompletedPayload(
        UUID learnerId,
        Long courseId
) {
}
