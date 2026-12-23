package com.syskan.lms.content.domain.event;

import java.util.UUID;
import java.time.Instant;
import java.util.Objects;

/** Payload of CourseCompleted on progress.events (we send it). Replaces P2's enrollmentService.markCompleted call. */
public record CourseCompleted(UUID learnerId, Long courseId, int requiredLessons, Instant completedAt) {

    public CourseCompleted {
        Objects.requireNonNull(learnerId, "learnerId is required");
        Objects.requireNonNull(courseId, "courseId is required");
        Objects.requireNonNull(completedAt, "completedAt is required");
    }
}
