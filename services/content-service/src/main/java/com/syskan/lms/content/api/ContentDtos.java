package com.syskan.lms.content.api;

import com.syskan.lms.content.domain.LessonType;
import com.syskan.lms.content.domain.ProgressStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/**
 * Request and response bodies. Field names match P2 exactly, so the frontend (lms.ts) keeps working.
 */
public final class ContentDtos {

    private ContentDtos() {
    }

    public record ModuleRequest(@NotBlank @Size(max = 200) String title, @Size(max = 1000) String description) {
    }

    public record LessonRequest(@NotBlank @Size(max = 200) String title, @Size(max = 1000) String description,
            @NotNull LessonType type,
            @Size(max = 500) @Pattern(regexp = "^https?://\\S+$", message = "must be an http(s) URL") String resourceUrl,
            @Size(max = 20000) String contentText, @Positive @Max(600) Integer durationMinutes, Boolean required) {
    }

    /** Every id of the parent exactly once, in the new order. */
    public record ReorderRequest(@NotEmpty List<@NotNull Long> ids) {
    }

    /** resourceUrl and contentText are null (locked = true) until the learner enrolls. */
    public record LessonResponse(Long id, Long moduleId, Long courseId, String title, String description,
            LessonType type, String resourceUrl, String contentText, Integer durationMinutes, int sequenceNo,
            boolean required, boolean locked) {
    }

    public record ModuleResponse(Long id, Long courseId, String title, String description, int sequenceNo,
            List<LessonResponse> lessons) {
    }

    public record CourseOutlineResponse(Long courseId, String courseTitle, boolean canManage, boolean enrolled,
            List<ModuleResponse> modules) {
    }

    /**
     * A lesson's text for enrollment-assessment-service's AI quiz drafting. text is at most
     * app.content.ai-text-max-chars long (8,000 by default); truncated says whether it was cut.
     */
    public record LessonTextResponse(Long lessonId, Long courseId, String title, LessonType type, String text,
            int length, boolean truncated) {
    }

    public record ProgressRequest(@NotNull ProgressStatus status) {
    }

    public record LessonProgressItem(Long lessonId, ProgressStatus status, Instant completedAt) {
    }

    public record CourseProgressResponse(Long courseId, int requiredLessons, int completedRequiredLessons,
            int percent, boolean completed, Long resumeLessonId, List<LessonProgressItem> lessons) {
    }
}
