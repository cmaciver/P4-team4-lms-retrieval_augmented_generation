package com.project3.lms.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "review_projection")
public class ReviewProjection {

    @Id
    @Column(name = "review_id", length = 64)
    private String reviewId;

    @Column(name = "course_id", nullable = false, length = 64)
    private String courseId;

    @Column(name = "learner_id", length = 64)
    private String learnerId;

    @Column(nullable = false)
    private int rating;

    @Column(name = "moderation_status", nullable = false, length = 20)
    private String moderationStatus;   // PENDING | APPROVED | REJECTED
}
