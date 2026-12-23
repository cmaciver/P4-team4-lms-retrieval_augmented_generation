package com.syskan.lms.content.application;

import java.util.UUID;
import com.syskan.lms.content.api.ContentDtos.CourseProgressResponse;
import com.syskan.lms.content.api.ContentDtos.LessonProgressItem;
import com.syskan.lms.content.common.ApiException;
import com.syskan.lms.content.domain.Lesson;
import com.syskan.lms.content.domain.LessonProgress;
import com.syskan.lms.content.domain.ProgressStatus;
import com.syskan.lms.content.domain.event.CourseCompleted;
import com.syskan.lms.content.domain.event.LessonCompleted;
import com.syskan.lms.content.infrastructure.persistence.LessonProgressRepository;
import com.syskan.lms.content.security.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lesson progress (ported from P2's ProgressService).
 * Completion % = completed required lessons / required lessons.
 * In P2, reaching 100% called enrollmentService.markCompleted; here it sends CourseCompleted on
 * progress.events instead, through the outbox, in the same transaction as the progress change.
 */
@Service
@Transactional
public class ProgressService {

    private final LessonProgressRepository progress;
    private final ContentService content;
    private final CourseAccess access;
    private final ProgressEventPublisher events;
    private final Clock clock;

    public ProgressService(LessonProgressRepository progress, ContentService content, CourseAccess access,
            ProgressEventPublisher events, Clock clock) {
        this.progress = progress;
        this.content = content;
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    public CourseProgressResponse update(Long lessonId, ProgressStatus status, CurrentUser user) {
        Lesson lesson = content.findLesson(lessonId);
        Long courseId = access.visible(lesson.courseId(), user).getCourseId();
        requireEnrolled(user, courseId);

        Instant now = clock.instant();
        LessonProgress row = progress.findByLearnerIdAndLessonId(user.id(), lessonId)
                .orElseGet(() -> LessonProgress.start(user.id(), lesson, now));
        boolean newlyCompleted = row.changeTo(status, now);
        progress.save(row);

        CourseProgressResponse result = calculate(user.id(), courseId);
        if (newlyCompleted) {
            events.lessonCompleted(new LessonCompleted(user.id(), courseId, lesson.getModule().getId(), lessonId,
                    row.getCompletedAt(), result.percent()));
            // Only a required lesson can be the one that finishes the course; checking this avoids
            // a second CourseCompleted when an optional lesson is completed afterwards.
            if (lesson.isRequired() && result.completed() && !access.hasCompleted(user, courseId)) {
                events.courseCompleted(new CourseCompleted(user.id(), courseId, result.requiredLessons(), now));
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public CourseProgressResponse forCourse(Long courseId, CurrentUser user) {
        access.visible(courseId, user);
        requireEnrolled(user, courseId);
        return calculate(user.id(), courseId);
    }

    CourseProgressResponse calculate(UUID learnerId, Long courseId) {
        List<Lesson> lessons = content.lessonsOfCourse(courseId);
        Map<Long, LessonProgress> byLesson = progress.findByLearnerIdAndCourseId(learnerId, courseId).stream()
                .collect(Collectors.toMap(p -> p.getLesson().getId(), Function.identity()));

        int required = 0;
        int done = 0;
        Long resume = null;
        Long firstUnfinished = null;
        List<LessonProgressItem> items = new ArrayList<>();
        for (Lesson lesson : lessons) {
            LessonProgress p = byLesson.get(lesson.getId());
            ProgressStatus status = p == null ? ProgressStatus.NOT_STARTED : p.getStatus();
            items.add(new LessonProgressItem(lesson.getId(), status, p == null ? null : p.getCompletedAt()));
            if (lesson.isRequired()) {
                required++;
                if (status == ProgressStatus.COMPLETED) {
                    done++;
                }
            }
            if (resume == null && status == ProgressStatus.IN_PROGRESS) {
                resume = lesson.getId();
            }
            if (firstUnfinished == null && status != ProgressStatus.COMPLETED) {
                firstUnfinished = lesson.getId();
            }
        }
        int percent = required == 0 ? 0 : (int) Math.round(done * 100.0 / required);
        boolean completed = required > 0 && done == required;
        return new CourseProgressResponse(courseId, required, done, percent, completed,
                resume != null ? resume : firstUnfinished, items);
    }

    private void requireEnrolled(CurrentUser user, Long courseId) {
        if (!access.isEnrolled(user, courseId)) {
            throw ApiException.forbidden("NOT_ENROLLED", "Enroll in this course to track progress.");
        }
    }
}
