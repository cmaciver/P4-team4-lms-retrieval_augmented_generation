package com.syskan.lms.content.infrastructure.messaging;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Remembers which incoming events we already handled (table processed_events), so a message
 * Kafka delivers twice is only acted on once.
 */
@Component
public class ProcessedEvents {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ProcessedEvents(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Records the event id. Returns true the first time, false if it was already there.
     * Must run in the same transaction as the business change: if that change rolls back,
     * so does this record, and the retry is treated as new.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean markIfFirst(UUID eventId) {
        int inserted = jdbc.update("INSERT IGNORE INTO processed_events (event_id, processed_at) VALUES (?, ?)",
                eventId.toString(), LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        return inserted == 1;
    }
}
