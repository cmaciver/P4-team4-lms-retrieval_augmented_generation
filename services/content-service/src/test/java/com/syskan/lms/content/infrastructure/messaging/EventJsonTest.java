package com.syskan.lms.content.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.syskan.lms.content.TestEvents;
import com.syskan.lms.content.domain.event.CourseArchived;
import com.syskan.lms.content.domain.event.EventEnvelope;
import com.syskan.lms.content.domain.event.MalformedEventException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;

class EventJsonTest {

    private final EventJson json = new EventJson(TestEvents.MAPPER);

    @Test
    void readsAValidEnvelope() {
        Long courseId = TestEvents.id();
        EventEnvelope sent = TestEvents.envelope("CourseArchived", Map.of("courseId", courseId));

        EventEnvelope read = json.read(TestEvents.json(sent));

        assertThat(read.eventId()).isEqualTo(sent.eventId());
        assertThat(json.payload(read, CourseArchived.class).courseId()).isEqualTo(courseId);
    }

    @Test
    void ignoresFieldsItDoesNotKnow() {
        String withExtra = """
                {"eventId":"%s","eventType":"X","schemaVersion":1,"payload":{},"addedLater":true}
                """.formatted(UUID.randomUUID());

        assertThat(json.read(withExtra).eventType()).isEqualTo("X");
    }

    /** Exactly what course-catalog-service sends (contracts/events/course/CoursePublished.v1.schema.json). */
    @Test
    void readsCourseCatalogsCoursePublished() {
        String fromCatalog = """
                {"eventId":"0b8f6a52-2d0e-4d7b-9a36-0d6d0f1c2b11","eventType":"CoursePublished","schemaVersion":1,
                 "occurredAt":"2026-12-17T15:04:05.123Z","traceId":"4bf92f3577b34da6a3ce929d0e0e4736",
                 "payload":{"courseId":42,"title":"Intro to Spring","trainerId":"7d1c2e3f-4a5b-4c6d-8e7f-0a1b2c3d4e5f"}}
                """;

        var payload = json.payload(json.read(fromCatalog), com.syskan.lms.content.domain.event.CoursePublished.class);

        assertThat(payload.courseId()).isEqualTo(42L);
        assertThat(payload.trainerId()).hasToString("7d1c2e3f-4a5b-4c6d-8e7f-0a1b2c3d4e5f");
        assertThat(payload.title()).isEqualTo("Intro to Spring");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "   ",
            "not json",
            "{\"eventType\":\"X\",\"payload\":{}}",
            "{\"eventId\":\"6b7c8d9e-0f1a-4b2c-8d3e-4f5a6b7c8d9e\",\"payload\":{}}",
            "{\"eventId\":\"6b7c8d9e-0f1a-4b2c-8d3e-4f5a6b7c8d9e\",\"eventType\":\"X\"}",
            "{\"eventId\":\"6b7c8d9e-0f1a-4b2c-8d3e-4f5a6b7c8d9e\",\"eventType\":\"X\",\"payload\":[1]}"
    })
    void rejectsMalformedMessages(String message) {
        assertThatThrownBy(() -> json.read(message)).isInstanceOf(MalformedEventException.class);
    }

    @Test
    void rejectsPayloadMissingARequiredField() {
        EventEnvelope event = TestEvents.envelope("CourseArchived", Map.of("other", 1));

        assertThatThrownBy(() -> json.payload(event, CourseArchived.class))
                .isInstanceOf(MalformedEventException.class)
                .hasMessageContaining("CourseArchived");
    }

    @Test
    void wrapAddsIdVersionAndCurrentTraceId() {
        MDC.put("traceId", "abc123");
        try {
            Instant now = Instant.parse("2026-12-17T10:00:00Z");
            EventEnvelope envelope = json.wrap("CourseArchived", new CourseArchived(TestEvents.id()), now);

            assertThat(envelope.eventId()).isNotNull();
            assertThat(envelope.schemaVersion()).isEqualTo(1);
            assertThat(envelope.occurredAt()).isEqualTo(now);
            assertThat(envelope.traceId()).isEqualTo("abc123");
            assertThat(json.write(envelope)).contains("\"occurredAt\":\"2026-12-17T10:00:00Z\"");
        } finally {
            MDC.remove("traceId");
        }
    }

    @Test
    void writeFailureIsReported() throws Exception {
        ObjectMapper broken = mock(ObjectMapper.class);
        when(broken.copy()).thenReturn(broken);
        when(broken.disable(any(DeserializationFeature.class))).thenReturn(broken);
        when(broken.disable(any(SerializationFeature.class))).thenReturn(broken);
        when(broken.writeValueAsString(any())).thenThrow(new JsonProcessingException("boom") { });
        EventEnvelope envelope = TestEvents.envelope("X", Map.of());

        assertThatThrownBy(() -> new EventJson(broken).write(envelope))
                .isInstanceOf(IllegalStateException.class);
    }
}
