package com.syskan.lms.content.domain.event;

import java.util.UUID;
import java.time.Instant;
import java.util.Objects;

/**
 * Payload of LessonCompleted on progress.events (we send it).
 * completionPercent is the learner's course progress after this lesson (required lessons only, 0-100);
 * notification-reporting uses it for progress reports.
 */
public record LessonCompleted(UUID learnerId, Long courseId, Long moduleId, Long lessonId, Instant completedAt,
        int completionPercent) {

    public LessonCompleted {
        Objects.requireNonNull(learnerId, "learnerId is required");
        Objects.requireNonNull(courseId, "courseId is required");
        Objects.requireNonNull(moduleId, "moduleId is required");
        Objects.requireNonNull(lessonId, "lessonId is required");
        Objects.requireNonNull(completedAt, "completedAt is required");
        if (completionPercent < 0 || completionPercent > 100) {
            throw new IllegalArgumentException("completionPercent must be 0-100");
        }
    }
}
