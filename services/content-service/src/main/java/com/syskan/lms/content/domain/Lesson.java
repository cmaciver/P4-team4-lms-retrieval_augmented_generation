package com.syskan.lms.content.domain;

import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One lesson inside a module. */
@Entity
@Table(name = "lesson")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Lesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "module_id", nullable = false)
    private CourseModule module;

    /** 1-based order inside the module. Unique per module. */
    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private LessonType type;

    /** The text of a TEXT lesson (also what M4 reads for AI quiz drafting). */
    @Column(name = "body_text", columnDefinition = "MEDIUMTEXT")
    private String bodyText;

    @Column(name = "resource_url", length = 1000)
    private String resourceUrl;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    /** Completion % only counts required lessons. */
    @Column(name = "is_required", nullable = false)
    private boolean required;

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

    /** Everything a trainer can set on a lesson. */
    public record Details(String title, String description, LessonType type, String resourceUrl, String bodyText,
            Integer durationMinutes, boolean required) {
    }

    public static Lesson create(CourseModule module, int position, Details details, UUID createdBy, Instant now) {
        Lesson lesson = new Lesson();
        lesson.module = module;
        lesson.position = position;
        lesson.createdBy = createdBy;
        lesson.createdAt = now;
        lesson.edit(details, now);
        return lesson;
    }

    public void edit(Details details, Instant now) {
        this.title = details.title();
        this.description = details.description();
        this.type = details.type();
        this.resourceUrl = details.resourceUrl();
        this.bodyText = details.bodyText();
        this.durationMinutes = details.durationMinutes();
        this.required = details.required();
        this.updatedAt = now;
    }

    public void moveTo(int position, Instant now) {
        this.position = position;
        this.updatedAt = now;
    }

    public Long courseId() {
        return module.getCourseId();
    }
}
