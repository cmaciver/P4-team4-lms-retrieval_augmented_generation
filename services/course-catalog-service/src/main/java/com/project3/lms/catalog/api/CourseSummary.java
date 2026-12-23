package com.project3.lms.catalog.api;

import java.time.Instant;
import java.util.UUID;

import com.project3.lms.catalog.application.CourseNumbers.Numbers;
import com.project3.lms.catalog.domain.Course;
import com.project3.lms.catalog.domain.CourseStatus;

public record CourseSummary(long courseId, String title, String description, String category, CourseStatus status,
                            UUID trainerId, String trainerName, int moduleCount, int lessonCount,
                            long enrollmentCount, Double averageRating, long reviewCount, Instant updatedAt) {

    public static CourseSummary of(Course c, Numbers n) {
        return new CourseSummary(c.getId(), c.getTitle(), c.getDescription(), c.getCategoryName(), c.getStatus(),
                c.getTrainerId(), c.getTrainerName(), 0, 0,
                n.enrollmentCount(), n.averageRating(), n.reviewCount(), c.getUpdatedAt());
    }
}
