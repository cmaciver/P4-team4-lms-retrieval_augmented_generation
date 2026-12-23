package com.project3.lms.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/** Our copy of a course from course-catalog-service. */
@Entity
@Table(name = "course_ref")
public class CourseRef {

    @Id
    @Column(name = "course_id")
    private Long courseId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "trainer_id", nullable = false, length = 36)
    private UUID trainerId;

    /** DRAFT, PUBLISHED or ARCHIVED, as the catalog says. */
    @Column(name = "status", nullable = false, length = 20)
    private String status;

    protected CourseRef() {
    }

    public CourseRef(Long courseId, String title, UUID trainerId, String status) {
        this.courseId = courseId;
        this.title = title;
        this.trainerId = trainerId;
        this.status = status;
    }

    public Long getCourseId() {
        return courseId;
    }

    public String getTitle() {
        return title;
    }

    public UUID getTrainerId() {
        return trainerId;
    }

    public String getStatus() {
        return status;
    }
}
