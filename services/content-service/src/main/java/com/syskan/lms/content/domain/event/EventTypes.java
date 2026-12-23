package com.syskan.lms.content.domain.event;

/** The eventType values this service reads or writes. Must match contracts/events/. */
public final class EventTypes {

    // course.events (in)
    public static final String COURSE_PUBLISHED = "CoursePublished";
    /** Not sent by course-catalog yet (suggested); handled like CourseUpdated. */
    public static final String COURSE_CREATED = "CourseCreated";
    public static final String COURSE_UPDATED = "CourseUpdated";
    public static final String COURSE_ARCHIVED = "CourseArchived";

    // enrollment.events (in)
    public static final String ENROLLMENT_CONFIRMED = "EnrollmentConfirmed";
    public static final String ENROLLMENT_REJECTED = "EnrollmentRejected";
    public static final String ENROLLMENT_CANCELLED = "EnrollmentCancelled";
    public static final String ENROLLMENT_COMPLETED = "EnrollmentCompleted";

    // progress.events (out)
    public static final String LESSON_COMPLETED = "LessonCompleted";
    public static final String COURSE_COMPLETED = "CourseCompleted";

    // progress.commands (in) and saga replies on enrollment.events (out)
    public static final String INITIALIZE_PROGRESS = "InitializeProgress";
    public static final String PROGRESS_INITIALIZED = "ProgressInitialized";
    public static final String PROGRESS_INITIALIZATION_FAILED = "ProgressInitializationFailed";

    private EventTypes() {
    }
}
