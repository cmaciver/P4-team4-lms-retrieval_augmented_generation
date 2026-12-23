package com.project3.lms.infrastructure.messaging.kafka.inbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedMessageRepository
        extends JpaRepository<ProcessedMessage, String> {

    @Modifying
    @Query(value = """
            INSERT IGNORE INTO processed_messages
                (event_id, consumer_name)
            VALUES
                (:eventId, :consumerName)
            """, nativeQuery = true)
    int insertIfNotProcessed(
            @Param("eventId") String eventId,
            @Param("consumerName") String consumerName
    );
}