
package com.project3.lms.infrastructure.messaging.kafka.event;

import java.time.Instant;

public record EventEnvelope<T>(
        String eventId,
        String eventType,
        int schemaVersion,
        Instant occurredAt,
        String traceId,
        T payload
) {
}

