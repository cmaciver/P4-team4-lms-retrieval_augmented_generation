package com.syskan.lms.content.domain.event;

/** Kafka topic names. Must match contracts/events/ (one schema file per event type). */
public final class Topics {

    /** Published by course-catalog-service; we keep a local copy of each course. */
    public static final String COURSE_EVENTS = "course.events";
    /** Published by enrollment-assessment-service; we keep a local copy of who is enrolled. */
    public static final String ENROLLMENT_EVENTS = "enrollment.events";
    /** Ours: LessonCompleted, CourseCompleted. */
    public static final String PROGRESS_EVENTS = "progress.events";
    /** Optional saga step (see contracts/events/enrollment/InitializeProgress.v1.schema.json). */
    public static final String PROGRESS_COMMANDS = "progress.commands";
    /**
     * Where saga replies go. Same topic course-catalog-service uses for its CourseValidated/CourseRejected
     * replies, so the saga listens in one place.
     */
    public static final String SAGA_REPLIES = ENROLLMENT_EVENTS;

    /** Messages that keep failing are parked on "&lt;topic&gt;.DLT". */
    public static final String DLT_SUFFIX = ".DLT";

    private Topics() {
    }
}
