package com.project3.lms.catalog.infrastructure.messaging;

import java.time.Instant;
import java.util.UUID;

import com.project3.lms.catalog.common.Trace;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Saves events for OutboxRelay to send. */
@Component
public class Outbox {

    private final JdbcClient db;
    private final ObjectMapper json;
    private final Tracer tracer;

    Outbox(JdbcClient db, ObjectMapper json, Tracer tracer) {
        this.db = db;
        this.json = json;
        this.tracer = tracer;
    }

    /** Call inside the same transaction. */
    public void append(UUID eventId, String topic, String key, String type, Object payload) {
        String traceId = Trace.current() != null ? Trace.current() : traceIdOf(tracer.currentSpan());
        Span span = tracer.currentSpan();
        if (span != null && !span.context().traceId().equals(traceId)) {
            span = null;
        }
        Event event = new Event(eventId.toString(), type, 1, Instant.now(), traceId, json.valueToTree(payload));
        db.sql("insert into outbox_event (id, topic, message_key, body, traceparent) values (?, ?, ?, ?, ?)")
                .params(eventId.toString(), topic, key, json.valueToTree(event).toString(), traceparent(traceId, span))
                .update();
    }

    private static String traceIdOf(Span span) {
        return span == null ? null : span.context().traceId();
    }

    private static String traceparent(String traceId, Span span) {
        if (traceId == null) {
            return null;
        }
        String parent = span != null ? span.context().spanId() : Trace.newId().substring(0, 16);
        return "00-" + traceId + "-" + parent + "-01";
    }

    public boolean resend(UUID eventId) {
        return db.sql("update outbox_event set sent_at = null where id = ?").param(eventId.toString()).update() > 0;
    }
}
