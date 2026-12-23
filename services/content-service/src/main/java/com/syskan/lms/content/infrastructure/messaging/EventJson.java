package com.syskan.lms.content.infrastructure.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.syskan.lms.content.domain.event.EventEnvelope;
import com.syskan.lms.content.domain.event.MalformedEventException;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/** Turns Kafka message text into envelopes and payload records, and back. */
@Component
public class EventJson {

    private final ObjectMapper mapper;

    /**
     * Uses its own copy of Spring's ObjectMapper with the two settings the contract depends on,
     * so a change to the app-wide JSON settings cannot change our messages:
     * unknown fields are ignored (a producer may add fields), and times are ISO-8601 strings.
     */
    public EventJson(ObjectMapper mapper) {
        this.mapper = mapper.copy()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    /** Reads an incoming message. Throws {@link MalformedEventException} if it is not a valid envelope. */
    public EventEnvelope read(String message) {
        if (message == null || message.isBlank()) {
            throw new MalformedEventException("Empty message");
        }
        EventEnvelope envelope;
        try {
            envelope = mapper.readValue(message, EventEnvelope.class);
        } catch (JsonProcessingException e) {
            throw new MalformedEventException("Not a valid event envelope: " + e.getOriginalMessage(), e);
        }
        if (envelope.eventId() == null || envelope.eventType() == null
                || envelope.payload() == null || !envelope.payload().isObject()) {
            throw new MalformedEventException("Envelope needs eventId, eventType and an object payload");
        }
        return envelope;
    }

    /** Converts the envelope's payload to the record for its event type. */
    public <T> T payload(EventEnvelope envelope, Class<T> type) {
        try {
            return mapper.treeToValue(envelope.payload(), type);
        } catch (JsonProcessingException e) {
            throw new MalformedEventException(
                    "Bad " + envelope.eventType() + " payload: " + e.getOriginalMessage(), e);
        }
    }

    /** Wraps a payload in a new envelope (new eventId, current trace id if there is one). */
    public EventEnvelope wrap(String eventType, Object payload, Instant now) {
        return new EventEnvelope(UUID.randomUUID(), eventType, EventEnvelope.CURRENT_SCHEMA_VERSION, now,
                MDC.get("traceId"), mapper.valueToTree(payload));
    }

    public String write(EventEnvelope envelope) {
        try {
            return mapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize " + envelope.eventType(), e);
        }
    }
}
