package com.project3.lms.catalog.infrastructure.messaging;

import java.time.Instant;

import com.fasterxml.jackson.databind.JsonNode;

public record Event(String eventId, String eventType, int schemaVersion, Instant occurredAt, String traceId,
                    JsonNode payload) {
}
