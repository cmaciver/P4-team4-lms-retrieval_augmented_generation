package com.syskan.lms.content.domain.event;

import java.util.UUID;


/** Saga reply (on enrollment.events): the learner's progress is set up. */
public record ProgressInitialized(String sagaId, Long enrollmentId, UUID learnerId, Long courseId) {

    public static ProgressInitialized from(InitializeProgress command) {
        return new ProgressInitialized(command.sagaId(), command.enrollmentId(), command.learnerId(), command.courseId());
    }
}
