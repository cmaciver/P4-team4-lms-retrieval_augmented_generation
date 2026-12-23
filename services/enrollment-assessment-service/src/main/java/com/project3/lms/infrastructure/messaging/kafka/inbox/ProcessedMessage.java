package com.project3.lms.infrastructure.messaging.kafka.inbox;

import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "processed_messages")
public class ProcessedMessage {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "event_id", length = 36, nullable = false)
    private String eventId;

    @Column(name = "consumer_name", length = 100, nullable = false)
    private String consumerName;

    @Column(name = "processed_at", insertable = false, updatable = false)
    private LocalDateTime processedAt;

    protected ProcessedMessage() {
    }

    public ProcessedMessage(String eventId, String consumerName) {
        this.eventId = eventId;
        this.consumerName = consumerName;
    }

}