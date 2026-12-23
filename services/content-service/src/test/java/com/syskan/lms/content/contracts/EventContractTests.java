package com.syskan.lms.content.contracts;

import static com.syskan.lms.content.TestEvents.envelope;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.syskan.lms.content.EventContracts;
import com.syskan.lms.content.IntegrationTest;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.application.CourseRefSync;
import com.syskan.lms.content.application.ProgressEventPublisher;
import com.syskan.lms.content.application.ProgressInitialization;
import com.syskan.lms.content.domain.event.CourseCompleted;
import com.syskan.lms.content.domain.event.LessonCompleted;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Every message content-service sends, exactly as it leaves the outbox, must match its schema in
 * contracts/events. Also checks no schema in contracts/events/progress is left untested.
 */
class EventContractTests extends IntegrationTest {

    @Autowired ProgressEventPublisher publisher;
    @Autowired ProgressInitialization saga;
    @Autowired CourseRefSync courses;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;

    private final List<String> checked = new ArrayList<>();

    @AfterEach
    void clearTrace() {
        MDC.remove("traceId");
    }

    @Test
    void everyMessageWeSendMatchesItsContract() throws Exception {
        UUID learnerId = UUID.randomUUID();
        Long courseId = TestEvents.id();
        MDC.put("traceId", "4bf92f3577b34da6a3ce929d0e0e4736");   // as tracing sets it during a request
        tx.executeWithoutResult(status -> {
            publisher.lessonCompleted(new LessonCompleted(learnerId, courseId, TestEvents.id(), TestEvents.id(),
                    Instant.now(), 50));
            publisher.courseCompleted(new CourseCompleted(learnerId, courseId, 4, Instant.now()));
        });
        MDC.remove("traceId");
        checkAll("SELECT payload FROM outbox_event WHERE message_key = ?", learnerId.toString());

        // Saga replies: one success, one failure (traceId null here, which is also allowed).
        Long published = TestEvents.id();
        courses.handle(envelope("CoursePublished", Map.of("courseId", published, "trainerId", UUID.randomUUID())));
        Long okEnrollment = TestEvents.id();
        Long failedEnrollment = TestEvents.id();
        saga.handle(envelope("InitializeProgress", Map.of("sagaId", "saga-1", "enrollmentId", okEnrollment,
                "learnerId", UUID.randomUUID(), "courseId", published)));
        saga.handle(envelope("InitializeProgress", Map.of("sagaId", "saga-2", "enrollmentId", failedEnrollment,
                "learnerId", UUID.randomUUID(), "courseId", TestEvents.id())));
        checkAll("SELECT payload FROM outbox_event WHERE aggregate_id = ?", okEnrollment.toString());
        checkAll("SELECT payload FROM outbox_event WHERE aggregate_id = ?", failedEnrollment.toString());

        assertThat(checked).containsExactlyInAnyOrderElementsOf(EventContracts.typesIn("progress"));
    }

    private void checkAll(String sql, String arg) throws Exception {
        List<String> rows = jdbc.queryForList(sql, String.class, arg);
        assertThat(rows).isNotEmpty();
        for (String row : rows) {
            JsonNode envelope = TestEvents.MAPPER.readTree(row);
            EventContracts.check(envelope);
            checked.add(envelope.get("eventType").asText());
        }
    }
}
