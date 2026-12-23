package com.syskan.lms.content.domain;

import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A section of a course ("Week 1"). Called CourseModule to avoid clashing with Java modules. */
@Entity
@Table(name = "course_module")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CourseModule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    /** 1-based order inside the course. Unique per course. */
    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "created_by", length = 36)
    private UUID createdBy;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public static CourseModule create(Long courseId, int position, String title, String description, UUID createdBy,
            Instant now) {
        CourseModule module = new CourseModule();
        module.courseId = courseId;
        module.position = position;
        module.createdBy = createdBy;
        module.createdAt = now;
        module.edit(title, description, now);
        return module;
    }

    public void edit(String title, String description, Instant now) {
        this.title = title;
        this.description = description;
        this.updatedAt = now;
    }

    public void moveTo(int position, Instant now) {
        this.position = position;
        this.updatedAt = now;
    }
}
