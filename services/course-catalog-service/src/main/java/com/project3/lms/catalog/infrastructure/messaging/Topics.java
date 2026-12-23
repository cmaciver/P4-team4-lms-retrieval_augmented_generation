package com.project3.lms.catalog.infrastructure.messaging;

public final class Topics {

    public static final String COURSE_EVENTS = "course.events";
    public static final String ENROLLMENT_EVENTS = "enrollment.events";
    public static final String REVIEW_EVENTS = "review.events";
    public static final String VALIDATION_COMMANDS = "enrollment.commands";
    public static final String VALIDATION_REPLIES = "enrollment.events";
    public static final String DEAD_LETTER_SUFFIX = ".DLT";

    private Topics() {
    }
}
