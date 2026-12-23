package com.syskan.lms.content.infrastructure.messaging;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Plain SQL access to the outbox_event table. */
@Repository
public class OutboxRepository {

    /** One unsent message, as the relay needs it. */
    public record PendingMessage(UUID id, String topic, String key, String value) {
    }

    private final JdbcTemplate jdbc;

    public OutboxRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, String aggregateType, String aggregateId, String eventType, String topic,
            String messageKey, String envelopeJson, Instant createdAt) {
        jdbc.update("""
                INSERT INTO outbox_event
                  (id, aggregate_type, aggregate_id, event_type, topic, message_key, payload, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id.toString(), aggregateType, aggregateId, eventType, topic, messageKey, envelopeJson,
                utc(createdAt));
    }

    /**
     * Oldest unsent messages, locked for this transaction. SKIP LOCKED lets a second copy of the
     * service work on other rows instead of waiting, so two relays never send the same row at once.
     */
    public List<PendingMessage> lockOldestUnpublished(int limit) {
        return jdbc.query("""
                SELECT id, topic, message_key, payload FROM outbox_event
                WHERE published_at IS NULL
                ORDER BY created_at
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new PendingMessage(UUID.fromString(rs.getString("id")), rs.getString("topic"),
                rs.getString("message_key"), rs.getString("payload")), limit);
    }

    public void markPublished(UUID id, Instant publishedAt) {
        jdbc.update("UPDATE outbox_event SET published_at = ? WHERE id = ?", utc(publishedAt), id.toString());
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
