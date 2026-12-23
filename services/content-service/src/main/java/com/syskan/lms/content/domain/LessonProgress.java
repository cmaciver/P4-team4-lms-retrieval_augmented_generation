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

/** One row per learner per lesson. Missing row = NOT_STARTED. */
@Entity
@Table(name = "lesson_progress")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LessonProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "learner_id", length = 36, nullable = false)
    private UUID learnerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    private Lesson lesson;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProgressStatus status;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "last_accessed_at")
    private Instant lastAccessedAt;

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

    public static LessonProgress start(UUID learnerId, Lesson lesson, Instant now) {
        LessonProgress progress = new LessonProgress();
        progress.learnerId = learnerId;
        progress.lesson = lesson;
        progress.status = ProgressStatus.NOT_STARTED;
        progress.createdBy = learnerId;
        progress.createdAt = now;
        progress.updatedAt = now;
        return progress;
    }

    /**
     * Same rules as P2: NOT_STARTED clears both times; IN_PROGRESS keeps the first start time;
     * COMPLETED keeps the first start and completion times.
     *
     * @return true if this call moved the lesson into COMPLETED
     */
    public boolean changeTo(ProgressStatus newStatus, Instant now) {
        boolean wasCompleted = status == ProgressStatus.COMPLETED;
        status = newStatus;
        switch (newStatus) {
            case NOT_STARTED -> {
                startedAt = null;
                completedAt = null;
            }
            case IN_PROGRESS -> {
                startedAt = startedAt == null ? now : startedAt;
                completedAt = null;
            }
            case COMPLETED -> {
                startedAt = startedAt == null ? now : startedAt;
                completedAt = completedAt == null ? now : completedAt;
            }
        }
        lastAccessedAt = now;
        updatedAt = now;
        return newStatus == ProgressStatus.COMPLETED && !wasCompleted;
    }
}
