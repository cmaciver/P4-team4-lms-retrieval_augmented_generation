package com.syskan.lms.content.domain.event;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

/**
 * The wrapper ("shipping label") around every Kafka message, as defined in contracts/events/envelope.schema.json.
 * The payload stays as raw JSON until a handler knows which record type to turn it into.
 */
public record EventEnvelope(
        UUID eventId,
        String eventType,
        int schemaVersion,
        Instant occurredAt,
        String traceId,
        JsonNode payload) {

    /** The version written on every event this service sends today. */
    public static final int CURRENT_SCHEMA_VERSION = 1;
}
