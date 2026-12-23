package com.syskan.lms.content.application;

import com.syskan.lms.content.domain.event.CourseCompleted;
import com.syskan.lms.content.domain.event.EventTypes;
import com.syskan.lms.content.domain.event.LessonCompleted;
import com.syskan.lms.content.domain.event.Topics;
import com.syskan.lms.content.infrastructure.messaging.OutboxWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Queues progress.events messages. The progress feature (PUT /lessons/{id}/progress) calls this
 * inside its own transaction, right after saving lesson_progress:
 *
 * <pre>{@code
 * @Transactional
 * public ProgressResponse complete(...) {
 *     progress.markCompleted(now);                 // business change
 *     publisher.lessonCompleted(new LessonCompleted(...));
 *     if (allRequiredLessonsDone) publisher.courseCompleted(new CourseCompleted(...));
 * }
 * }</pre>
 *
 * MANDATORY: calling it outside a transaction is a bug, and fails fast.
 */
@Service
public class ProgressEventPublisher {

    private final OutboxWriter outbox;

    public ProgressEventPublisher(OutboxWriter outbox) {
        this.outbox = outbox;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lessonCompleted(LessonCompleted event) {
        outbox.append(Topics.PROGRESS_EVENTS, event.learnerId(), "LessonProgress", event.lessonId(),
                EventTypes.LESSON_COMPLETED, event);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void courseCompleted(CourseCompleted event) {
        outbox.append(Topics.PROGRESS_EVENTS, event.learnerId(), "CourseProgress", event.courseId(),
                EventTypes.COURSE_COMPLETED, event);
    }
}
