package com.project3.lms.review.api;

import java.time.Instant;
import java.util.UUID;

import com.project3.lms.review.domain.ModerationStatus;
import com.project3.lms.review.domain.Review;

public record ReviewPublic(long reviewId, int rating, String comment, String reviewerName,
                           ModerationStatus moderationStatus, Instant createdAt, boolean mine) {

    public static ReviewPublic of(Review r, UUID readerId) {
        return new ReviewPublic(r.getId(), r.getRating(), r.getComment(), r.getLearnerName(), r.getStatus(),
                r.getCreatedAt(), r.getLearnerId().equals(readerId));
    }
}
