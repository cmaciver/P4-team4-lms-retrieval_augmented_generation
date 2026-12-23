package com.syskan.lms.content.domain.event;

import java.util.UUID;
import java.util.Objects;

/** Payload of CourseUpdated on course.events (title or trainer changed). */
public record CourseUpdated(Long courseId, UUID trainerId, String title) {

    public CourseUpdated {
        Objects.requireNonNull(courseId, "courseId is required");
        Objects.requireNonNull(trainerId, "trainerId is required");
    }
}
