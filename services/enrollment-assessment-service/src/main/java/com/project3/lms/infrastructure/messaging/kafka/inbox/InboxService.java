package com.project3.lms.infrastructure.messaging.kafka.inbox;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InboxService {

    private static final String CONSUMER_NAME =
            "enrollment-assessment-service";

    private final ProcessedMessageRepository processedMessageRepository;

    public InboxService(
            ProcessedMessageRepository processedMessageRepository
    ) {
        this.processedMessageRepository = processedMessageRepository;
    }

    @Transactional
    public boolean processOnce(String eventId, Runnable processing) {

        int inserted = processedMessageRepository.insertIfNotProcessed(
                eventId,
                CONSUMER_NAME
        );

        if (inserted == 0) {
            return false;
        }

        // Runs in the same transaction as the inbox insert.
        // If processing fails, the inbox insert rolls back too.
        processing.run();

        return true;
    }
}