package com.project3.lms.review.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** New and edited reviews need approval. */
@Entity
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long enrollmentId;
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID learnerId;
    private String learnerName;
    private Long courseId;
    private int rating;
    private String comment;

    @Enumerated(EnumType.STRING)
    private ModerationStatus status = ModerationStatus.PENDING;

    private String moderationReason;
    private Instant deletedAt;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = createdAt;

    @Version
    private long version;

    protected Review() {
    }

    public Review(long enrollmentId, long courseId, UUID learnerId, String learnerName, int rating, String comment) {
        this.enrollmentId = enrollmentId;
        this.courseId = courseId;
        this.learnerId = learnerId;
        this.learnerName = learnerName;
        this.rating = rating;
        this.comment = comment;
    }

    public void edit(int rating, String comment) {
        this.rating = rating;
        this.comment = comment;
        moderate(ModerationStatus.PENDING, null);
    }

    public void moderate(ModerationStatus decision, String reason) {
        status = decision;
        moderationReason = reason;
        updatedAt = Instant.now();
    }

    public void delete() {
        deletedAt = Instant.now();
    }

    public boolean isApproved() {
        return status == ModerationStatus.APPROVED;
    }

    public Long getId() {
        return id;
    }

    public Long getEnrollmentId() {
        return enrollmentId;
    }

    public UUID getLearnerId() {
        return learnerId;
    }

    public String getLearnerName() {
        return learnerName;
    }

    public Long getCourseId() {
        return courseId;
    }

    public int getRating() {
        return rating;
    }

    public String getComment() {
        return comment;
    }

    public ModerationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
