package com.syskan.lms.content.application;

import static com.syskan.lms.content.TestEvents.envelope;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.syskan.lms.content.IntegrationTest;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.domain.EnrolmentRef;
import com.syskan.lms.content.domain.EnrolmentRefId;
import com.syskan.lms.content.domain.EnrolmentStatus;
import com.syskan.lms.content.domain.event.EventEnvelope;
import com.syskan.lms.content.infrastructure.persistence.EnrolmentRefRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** The optional saga step (progress.commands), called directly (no Kafka). Replies are read from the outbox. */
class ProgressInitializationTests extends IntegrationTest {

    @Autowired ProgressInitialization handler;
    @Autowired CourseRefSync courseSync;
    @Autowired EnrolmentRefRepository enrolments;
    @Autowired JdbcTemplate jdbc;

    private final Long courseId = TestEvents.id();
    private final UUID learnerId = UUID.randomUUID();
    private final Long enrollmentId = TestEvents.id();
    private final String sagaId = "saga-" + TestEvents.id();

    @Test
    void publishedCourseCreatesPendingEnrolmentAndRepliesInitialized() {
        publishCourse();

        handler.handle(command());

        assertThat(enrolments.findById(EnrolmentRefId.of(courseId, learnerId)).orElseThrow().getStatus())
                .isEqualTo(EnrolmentStatus.PENDING);
        JsonNode reply = onlyReply();
        assertThat(reply.get("eventType").asText()).isEqualTo("ProgressInitialized");
        assertThat(reply.at("/payload/sagaId").asText()).isEqualTo(sagaId);
        assertThat(reply.at("/payload/learnerId").asText()).isEqualTo(learnerId.toString());
    }

    @Test
    void existingEnrolmentIsKept() {
        publishCourse();
        EnrolmentRefId id = EnrolmentRefId.of(courseId, learnerId);
        enrolments.save(EnrolmentRef.create(id, EnrolmentStatus.CONFIRMED, Instant.now()));

        handler.handle(command());

        assertThat(enrolments.findById(id).orElseThrow().getStatus()).isEqualTo(EnrolmentStatus.CONFIRMED);
        assertThat(onlyReply().get("eventType").asText()).isEqualTo("ProgressInitialized");
    }

    @Test
    void unknownCourseRepliesFailed() {
        handler.handle(command());

        JsonNode reply = onlyReply();
        assertThat(reply.get("eventType").asText()).isEqualTo("ProgressInitializationFailed");
        assertThat(reply.at("/payload/reason").asText()).isEqualTo("COURSE_NOT_FOUND");
        assertThat(enrolments.findById(EnrolmentRefId.of(courseId, learnerId))).isEmpty();
    }

    @Test
    void archivedCourseRepliesFailed() {
        publishCourse();
        courseSync.handle(envelope("CourseArchived", Map.of("courseId", courseId)));

        handler.handle(command());

        assertThat(onlyReply().at("/payload/reason").asText()).isEqualTo("COURSE_NOT_PUBLISHED");
    }

    @Test
    void duplicateCommandRepliesOnce() {
        publishCourse();
        EventEnvelope command = command();

        handler.handle(command);
        handler.handle(command);

        assertThat(replies()).hasSize(1);
    }

    @Test
    void otherCommandTypesAreIgnored() {
        handler.handle(envelope("ResetProgress", Map.of("enrollmentId", enrollmentId)));

        assertThat(replies()).isEmpty();
    }

    private void publishCourse() {
        courseSync.handle(envelope("CoursePublished", Map.of("courseId", courseId, "trainerId", UUID.randomUUID())));
    }

    private EventEnvelope command() {
        return envelope("InitializeProgress",
                Map.of("sagaId", sagaId, "enrollmentId", enrollmentId, "learnerId", learnerId, "courseId", courseId));
    }

    private List<String> replies() {
        return jdbc.queryForList("""
                SELECT payload FROM outbox_event
                WHERE aggregate_id = ? AND topic = 'enrollment.events' AND message_key = ?
                """, String.class, enrollmentId.toString(), enrollmentId.toString());
    }

    private JsonNode onlyReply() {
        List<String> replies = replies();
        assertThat(replies).hasSize(1);
        try {
            return TestEvents.MAPPER.readTree(replies.get(0));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
