package com.syskan.lms.content.application;

import static com.syskan.lms.content.TestEvents.envelope;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.syskan.lms.content.IntegrationTest;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.domain.CourseRef;
import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.event.EventEnvelope;
import com.syskan.lms.content.domain.event.MalformedEventException;
import com.syskan.lms.content.infrastructure.persistence.CourseRefRepository;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** course.events handling, called directly (no Kafka) so every branch is checked exactly. */
class CourseRefSyncTests extends IntegrationTest {

    @Autowired CourseRefSync sync;
    @Autowired CourseRefRepository courses;
    @Autowired JdbcTemplate jdbc;

    @Test
    void coursePublishedCreatesLocalCopy() {
        Long courseId = TestEvents.id();
        UUID trainerId = UUID.randomUUID();

        sync.handle(envelope("CoursePublished", Map.of("courseId", courseId, "trainerId", trainerId, "title", "T")));

        CourseRef course = courses.findById(courseId).orElseThrow();
        assertThat(course.getTrainerId()).isEqualTo(trainerId);
        assertThat(course.getStatus()).isEqualTo(CourseStatus.PUBLISHED);
        assertThat(course.getSyncedAt()).isNotNull();
    }

    @Test
    void republishingUpdatesTrainerAndReopensArchivedCourse() {
        Long courseId = TestEvents.id();
        UUID newTrainer = UUID.randomUUID();
        sync.handle(envelope("CoursePublished", Map.of("courseId", courseId, "trainerId", UUID.randomUUID())));
        sync.handle(envelope("CourseArchived", Map.of("courseId", courseId)));

        sync.handle(envelope("CoursePublished", Map.of("courseId", courseId, "trainerId", newTrainer)));

        CourseRef course = courses.findById(courseId).orElseThrow();
        assertThat(course.getTrainerId()).isEqualTo(newTrainer);
        assertThat(course.isPublished()).isTrue();
    }

    @Test
    void courseArchivedMarksCopyArchived() {
        Long courseId = TestEvents.id();
        sync.handle(envelope("CoursePublished", Map.of("courseId", courseId, "trainerId", UUID.randomUUID())));

        sync.handle(envelope("CourseArchived", Map.of("courseId", courseId)));

        assertThat(courses.findById(courseId).orElseThrow().getStatus()).isEqualTo(CourseStatus.ARCHIVED);
    }

    @Test
    void courseUpdatedChangesTrainerOfKnownCourse() {
        Long courseId = TestEvents.id();
        UUID newTrainer = UUID.randomUUID();
        sync.handle(envelope("CoursePublished", Map.of("courseId", courseId, "trainerId", UUID.randomUUID())));

        sync.handle(envelope("CourseUpdated", Map.of("courseId", courseId, "trainerId", newTrainer, "title", "New")));

        CourseRef course = courses.findById(courseId).orElseThrow();
        assertThat(course.getTrainerId()).isEqualTo(newTrainer);
        assertThat(course.isPublished()).isTrue();
    }

    @Test
    void courseUpdatedOrCreatedForUnknownCourseCreatesDraft() {
        Long updatedId = TestEvents.id();
        Long createdId = TestEvents.id();

        sync.handle(envelope("CourseUpdated", Map.of("courseId", updatedId, "trainerId", UUID.randomUUID(), "title", "Draft")));
        sync.handle(envelope("CourseCreated", Map.of("courseId", createdId, "trainerId", UUID.randomUUID(), "title", "New")));

        CourseRef draft = courses.findById(updatedId).orElseThrow();
        assertThat(draft.getStatus()).isEqualTo(CourseStatus.DRAFT);
        assertThat(draft.getTitle()).isEqualTo("Draft");
        assertThat(courses.findById(createdId).orElseThrow().getStatus()).isEqualTo(CourseStatus.DRAFT);
    }

    @Test
    void courseArchivedForUnknownCourseIsIgnored() {
        Long courseId = TestEvents.id();

        sync.handle(envelope("CourseArchived", Map.of("courseId", courseId)));

        assertThat(courses.findById(courseId)).isEmpty();
    }

    @Test
    void duplicateEventIsAppliedOnce() {
        Long courseId = TestEvents.id();
        UUID firstTrainer = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        sync.handle(envelope(eventId, "CoursePublished", Map.of("courseId", courseId, "trainerId", firstTrainer)));

        // Same eventId again (Kafka redelivery), even with different content: ignored.
        sync.handle(envelope(eventId, "CoursePublished",
                Map.of("courseId", courseId, "trainerId", UUID.randomUUID())));

        assertThat(courses.findById(courseId).orElseThrow().getTrainerId()).isEqualTo(firstTrainer);
    }

    @Test
    void unknownEventTypeIsSkippedButRemembered() {
        EventEnvelope event = envelope("CourseRenamed", Map.of("courseId", TestEvents.id()));

        sync.handle(event);

        assertThat(processed(event.eventId())).isEqualTo(1);
    }

    @Test
    void badPayloadThrowsAndRollsBackTheDuplicateRecord() {
        EventEnvelope missingTrainer = envelope("CoursePublished", Map.of("courseId", TestEvents.id()));

        assertThatThrownBy(() -> sync.handle(missingTrainer)).isInstanceOf(MalformedEventException.class);

        // Not marked as processed, so a fixed redelivery would still be handled.
        assertThat(processed(missingTrainer.eventId())).isZero();
    }

    private Integer processed(UUID eventId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM processed_events WHERE event_id = ?", Integer.class,
                eventId.toString());
    }
}
