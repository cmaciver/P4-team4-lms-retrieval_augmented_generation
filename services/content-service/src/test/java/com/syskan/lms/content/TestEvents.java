package com.syskan.lms.content;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.syskan.lms.content.domain.event.EventEnvelope;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Builds envelopes the way another team's service would send them. */
public final class TestEvents {

    public static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    private TestEvents() {
    }

    /** A random positive id, like the BIGINT ids every service uses. */
    public static long id() {
        return java.util.concurrent.ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
    }

    public static EventEnvelope envelope(String eventType, Map<String, ?> payload) {
        return envelope(UUID.randomUUID(), eventType, payload);
    }

    public static EventEnvelope envelope(UUID eventId, String eventType, Map<String, ?> payload) {
        return new EventEnvelope(eventId, eventType, 1, Instant.now(), null, MAPPER.valueToTree(payload));
    }

    public static String json(EventEnvelope envelope) {
        try {
            return MAPPER.writeValueAsString(envelope);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
