package com.syskan.lms.content.domain.event;


/** Saga reply (on enrollment.events): progress could not be set up, so the saga should reject the enrollment. */
public record ProgressInitializationFailed(String sagaId, Long enrollmentId, Reason reason) {

    public enum Reason {
        /** We have never seen this course on course.events. */
        COURSE_NOT_FOUND,
        /** The course exists but is archived. */
        COURSE_NOT_PUBLISHED
    }

    public static ProgressInitializationFailed from(InitializeProgress command, Reason reason) {
        return new ProgressInitializationFailed(command.sagaId(), command.enrollmentId(), reason);
    }
}
