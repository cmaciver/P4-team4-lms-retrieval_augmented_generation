package com.syskan.lms.content.domain.event;

import java.util.UUID;
import java.util.Objects;

/** Payload of CoursePublished on course.events. */
public record CoursePublished(Long courseId, UUID trainerId, String title) {

    public CoursePublished {
        Objects.requireNonNull(courseId, "courseId is required");
        Objects.requireNonNull(trainerId, "trainerId is required");
    }
}
