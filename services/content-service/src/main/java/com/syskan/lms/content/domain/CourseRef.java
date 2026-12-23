package com.syskan.lms.content.domain;

import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Our local copy of a course owned by course-catalog-service, kept up to date from course.events.
 * Lets us check "does this course exist, is it published, who is its trainer" without calling another service.
 */
@Entity
@Table(name = "course_ref")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CourseRef {

    @Id
    @Column(name = "course_id")
    private Long courseId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "trainer_id", length = 36, nullable = false)
    private UUID trainerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private CourseStatus status;

    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;

    public static CourseRef create(Long courseId, UUID trainerId, String title, CourseStatus status, Instant now) {
        CourseRef course = new CourseRef();
        course.courseId = courseId;
        course.status = status;
        course.update(trainerId, title, now);
        return course;
    }

    public void publish(UUID trainerId, String title, Instant now) {
        this.status = CourseStatus.PUBLISHED;
        update(trainerId, title, now);
    }

    /** Trainer or title changed; the status stays the same. */
    public void update(UUID trainerId, String title, Instant now) {
        this.trainerId = trainerId;
        this.title = title;
        this.syncedAt = now;
    }

    public void archive(Instant now) {
        this.status = CourseStatus.ARCHIVED;
        this.syncedAt = now;
    }

    public boolean isPublished() {
        return status == CourseStatus.PUBLISHED;
    }
}
