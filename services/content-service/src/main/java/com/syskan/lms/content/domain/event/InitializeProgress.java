package com.syskan.lms.content.domain.event;

import java.util.UUID;
import java.util.Objects;

/** Command on progress.commands, sent by the enrollment saga (optional, see contracts/events/enrollment/InitializeProgress.v1.schema.json). */
public record InitializeProgress(String sagaId, Long enrollmentId, UUID learnerId, Long courseId) {

    public InitializeProgress {
        Objects.requireNonNull(sagaId, "sagaId is required");
        Objects.requireNonNull(enrollmentId, "enrollmentId is required");
        Objects.requireNonNull(learnerId, "learnerId is required");
        Objects.requireNonNull(courseId, "courseId is required");
    }
}
