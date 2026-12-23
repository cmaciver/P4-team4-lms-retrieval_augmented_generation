package com.project3.lms.review.api;

import java.time.Instant;
import java.util.UUID;

import com.project3.lms.review.domain.ModerationStatus;
import com.project3.lms.review.domain.Review;

public record ReviewDetail(long reviewId, long enrollmentId, long courseId, String courseTitle, UUID reviewerId,
                           String reviewerName, int rating, String comment, ModerationStatus moderationStatus,
                           Instant createdAt, Instant updatedAt) {

    public static ReviewDetail of(Review r, String courseTitle) {
        return new ReviewDetail(r.getId(), r.getEnrollmentId(), r.getCourseId(), courseTitle, r.getLearnerId(),
                r.getLearnerName(), r.getRating(), r.getComment(), r.getStatus(), r.getCreatedAt(), r.getUpdatedAt());
    }
}
