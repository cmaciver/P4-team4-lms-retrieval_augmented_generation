

package com.project3.lms.infrastructure.messaging.kafka.outbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project3.lms.infrastructure.messaging.kafka.event.EventEnvelope;

@Service
public class OutboxService {

    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(
            OutboxRepository outboxRepository,
            ObjectMapper objectMapper) {

        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public String saveEvent(
            String aggregateType,
            String aggregateId,
            String eventType,
            String topic,
            String messageKey,
            String traceId,
            Object payload) {

        String eventId = UUID.randomUUID().toString();

        EventEnvelope<Object> envelope = new EventEnvelope<>(
                eventId,
                eventType,
                1,
                Instant.now(),
                traceId,
                payload
        );

        try {
            String serializedPayload =
                    objectMapper.writeValueAsString(envelope);

            OutboxEvent event = new OutboxEvent(
                    eventId,
                    aggregateType,
                    aggregateId,
                    eventType,
                    topic,
                    messageKey,
                    serializedPayload,
                    traceId
            );

            outboxRepository.save(event);

            return eventId;

        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Could not serialize outbox event: " + eventType,
                    exception
            );
        }
    }

    @Transactional(readOnly = true)
    public List<OutboxEvent> getPendingEvents() {
        return outboxRepository.findTop100ByStatusOrderByCreatedAtAsc(
                OutboxEvent.Status.PENDING
        );
    }

    @Transactional
    public void markPublished(String eventId) {
        OutboxEvent event = outboxRepository.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Outbox event not found: " + eventId
                ));

        event.markPublished();
    }

    @Transactional
    public void recordFailure(String eventId, String error) {
        OutboxEvent event = outboxRepository.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Outbox event not found: " + eventId
                ));

        event.recordFailure(error);
    }
}
