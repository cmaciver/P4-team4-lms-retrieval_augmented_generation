package com.syskan.lms.content.domain.event;

import java.util.Objects;

/** Payload of CourseArchived on course.events. */
public record CourseArchived(Long courseId) {

    public CourseArchived {
        Objects.requireNonNull(courseId, "courseId is required");
    }
}
