package com.syskan.lms.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.syskan.lms.content.IntegrationTest;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.domain.event.CourseCompleted;
import com.syskan.lms.content.domain.event.LessonCompleted;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

class ProgressEventPublisherTests extends IntegrationTest {

    @Autowired ProgressEventPublisher publisher;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;

    @Test
    void queuesBothEventsKeyedByLearner() {
        UUID learnerId = UUID.randomUUID();
        Long courseId = TestEvents.id();
        Long lessonId = TestEvents.id();

        tx.executeWithoutResult(status -> {
            publisher.lessonCompleted(new LessonCompleted(learnerId, courseId, TestEvents.id(), lessonId,
                    Instant.now(), 50));
            publisher.courseCompleted(new CourseCompleted(learnerId, courseId, 3, Instant.now()));
        });

        var rows = jdbc.queryForList("SELECT event_type, topic, aggregate_id FROM outbox_event WHERE message_key = ?"
                + " ORDER BY created_at", learnerId.toString());
        assertThat(rows).extracting(r -> r.get("event_type")).containsExactly("LessonCompleted", "CourseCompleted");
        assertThat(rows).extracting(r -> r.get("topic")).containsOnly("progress.events");
        assertThat(rows.get(0)).containsEntry("aggregate_id", lessonId.toString());
        assertThat(rows.get(1)).containsEntry("aggregate_id", courseId.toString());
    }

    @Test
    void rolledBackTransactionQueuesNothing() {
        UUID learnerId = UUID.randomUUID();

        tx.executeWithoutResult(status -> {
            publisher.courseCompleted(new CourseCompleted(learnerId, TestEvents.id(), 1, Instant.now()));
            status.setRollbackOnly();   // the business change failed
        });

        assertThat(jdbc.queryForList("SELECT id FROM outbox_event WHERE message_key = ?", learnerId.toString()))
                .isEmpty();
    }

    @Test
    void refusesToRunOutsideATransaction() {
        CourseCompleted event = new CourseCompleted(UUID.randomUUID(), TestEvents.id(), 1, Instant.now());

        assertThatThrownBy(() -> publisher.courseCompleted(event))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void requiredFieldsAreChecked() {
        assertThatThrownBy(() -> new LessonCompleted(null, TestEvents.id(), TestEvents.id(), TestEvents.id(),
                Instant.now(), 0)).hasMessageContaining("learnerId");
        assertThatThrownBy(() -> new LessonCompleted(UUID.randomUUID(), 2L, 3L, 4L, Instant.now(), 101))
                .hasMessageContaining("completionPercent");
        assertThatThrownBy(() -> new LessonCompleted(UUID.randomUUID(), 2L, 3L, 4L, Instant.now(), -1))
                .hasMessageContaining("completionPercent");
    }
}
