
package com.project3.lms.infrastructure.messaging.kafka.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxPublisher {

    private static final Logger logger =
            LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxService outboxService;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublisher(
            OutboxService outboxService,
            KafkaTemplate<String, String> kafkaTemplate) {

        this.outboxService = outboxService;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(
            fixedDelayString = "${outbox.publisher.fixed-delay:5000}"
    )
    public void publishPendingEvents() {

        List<OutboxEvent> pendingEvents =
                outboxService.getPendingEvents();

        for (OutboxEvent event : pendingEvents) {
            publishEvent(event);
        }
    }

    private void publishEvent(OutboxEvent event) {

        try {
            kafkaTemplate.send(
                    event.getTopic(),
                    event.getMessageKey(),
                    event.getPayload()
            ).get(10, TimeUnit.SECONDS);

            outboxService.markPublished(event.getEventId());

            logger.info(
                    "Published outbox event {} of type {} to topic {}",
                    event.getEventId(),
                    event.getEventType(),
                    event.getTopic()
            );

        } catch (Exception exception) {

            String errorMessage = exception.getMessage();

            if (errorMessage == null || errorMessage.isBlank()) {
                errorMessage = exception.getClass().getSimpleName();
            }

            try {
                outboxService.recordFailure(
                        event.getEventId(),
                        errorMessage
                );
            } catch (Exception persistenceException) {
                logger.error(
                        "Could not record publishing failure for event {}",
                        event.getEventId(),
                        persistenceException
                );
            }

            logger.error(
                    "Failed to publish outbox event {}",
                    event.getEventId(),
                    exception
            );
        }
    }
}
