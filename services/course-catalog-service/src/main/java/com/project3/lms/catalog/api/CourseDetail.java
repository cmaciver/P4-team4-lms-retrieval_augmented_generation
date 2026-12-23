package com.project3.lms.catalog.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project3.lms.catalog.application.CourseNumbers.Enrollment;
import com.project3.lms.catalog.application.CourseNumbers.Numbers;
import com.project3.lms.catalog.domain.Course;
import com.project3.lms.catalog.domain.CourseStatus;

public record CourseDetail(long courseId, String title, String description, String category, CourseStatus status,
                           UUID trainerId, String trainerName, List<Object> modules, int lessonCount, int totalMinutes,
                           long enrollmentCount, Double averageRating, long reviewCount,
                           Instant createdAt, Instant updatedAt, Viewer viewer) {

    public record Viewer(boolean loggedIn, boolean canEdit, boolean canEnroll, Long enrollmentId,
                         String enrollmentStatus, Integer progressPercent, Long reviewId) {

        public static Viewer of(boolean loggedIn, boolean canEdit, boolean canEnroll, Enrollment e) {
            return e == null
                    ? new Viewer(loggedIn, canEdit, canEnroll, null, null, null, null)
                    : new Viewer(loggedIn, canEdit, canEnroll, e.enrollmentId(), e.status(), null, e.reviewId());
        }
    }

    public static CourseDetail of(Course c, Numbers n, Viewer viewer) {
        return new CourseDetail(c.getId(), c.getTitle(), c.getDescription(), c.getCategoryName(), c.getStatus(),
                c.getTrainerId(), c.getTrainerName(), List.of(), 0, 0,
                n.enrollmentCount(), n.averageRating(), n.reviewCount(),
                c.getCreatedAt(), c.getUpdatedAt(), viewer);
    }
}
