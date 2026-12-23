package com.syskan.lms.content.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.syskan.lms.content.EventContracts;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.EnrolmentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * With tracing on (as in a real run), a request's trace id ends up in the Kafka message it causes,
 * so Tempo/Grafana can follow one click from the API through to other services.
 */
@AutoConfigureObservability(metrics = false)
@TestPropertySource(properties = "management.otlp.tracing.export.enabled=false")   // no Tempo in tests
class TracingTests extends ApiTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    void completingALessonPutsTheRequestsTraceIdInTheMessage() throws Exception {
        long courseId = course(CourseStatus.PUBLISHED);
        long lessonId = textLesson(module(courseId, "M"), "L", true);
        enrol(learnerId, courseId, EnrolmentStatus.CONFIRMED);

        call(PUT, "/api/v1/lessons/" + lessonId + "/progress", learner, "{\"status\":\"COMPLETED\"}")
                .andExpect(status().isOk());

        String row = jdbc.queryForObject("SELECT payload FROM outbox_event WHERE message_key = ? AND event_type = ?",
                String.class, learnerId.toString(), "LessonCompleted");
        JsonNode envelope = TestEvents.MAPPER.readTree(row);
        assertThat(envelope.get("traceId").asText()).matches("[0-9a-f]{32}");
        EventContracts.check(envelope);
    }
}
