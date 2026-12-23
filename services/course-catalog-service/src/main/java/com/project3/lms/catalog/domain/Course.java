package com.project3.lms.catalog.domain;

import java.time.Instant;
import java.util.UUID;

import com.project3.lms.catalog.common.ApiException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;

    @Enumerated(EnumType.STRING)
    private CourseStatus status = CourseStatus.DRAFT;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private UUID trainerId;
    private String trainerName;
    private Instant publishedAt;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = createdAt;

    @Version
    private long version;

    protected Course() {
    }

    public Course(UUID trainerId, String trainerName, String title, String description, Category category) {
        this.trainerId = trainerId;
        this.trainerName = trainerName;
        this.title = title;
        this.description = description;
        this.category = category;
    }

    public void edit(String title, String description, Category category) {
        if (status == CourseStatus.ARCHIVED) {
            throw ApiException.conflict("COURSE_ARCHIVED", "Archived courses can't be edited.");
        }
        this.title = title;
        this.description = description;
        this.category = category;
        updatedAt = Instant.now();
    }

    // only DRAFT to PUBLISHED to ARCHIVED
    public void publish() {
        moveTo(CourseStatus.DRAFT, CourseStatus.PUBLISHED);
        publishedAt = updatedAt;
    }

    public void archive() {
        moveTo(CourseStatus.PUBLISHED, CourseStatus.ARCHIVED);
    }

    private void moveTo(CourseStatus from, CourseStatus next) {
        if (status != from) {
            throw ApiException.conflict("INVALID_TRANSITION", "A " + status + " course can't become " + next + ".");
        }
        status = next;
        updatedAt = Instant.now();
    }

    public boolean isPublished() {
        return status == CourseStatus.PUBLISHED;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public String getCategoryName() {
        return category == null ? null : category.getName();
    }

    public CourseStatus getStatus() {
        return status;
    }

    public UUID getTrainerId() {
        return trainerId;
    }

    public String getTrainerName() {
        return trainerName;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
