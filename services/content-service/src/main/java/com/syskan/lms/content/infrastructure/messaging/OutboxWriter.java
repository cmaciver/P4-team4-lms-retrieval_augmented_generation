package com.syskan.lms.content.infrastructure.messaging;

import com.syskan.lms.content.domain.event.EventEnvelope;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only way this service sends a Kafka message: it saves the message in outbox_event,
 * and {@link OutboxRelay} sends it later. Because this joins the caller's transaction,
 * the message is saved if and only if the business change is saved.
 */
@Component
public class OutboxWriter {

    private final OutboxRepository outbox;
    private final EventJson json;
    private final Clock clock;

    public OutboxWriter(OutboxRepository outbox, EventJson json, Clock clock) {
        this.outbox = outbox;
        this.json = json;
        this.clock = clock;
    }

    /**
     * Queues a message.
     *
     * @param topic         where it goes
     * @param key           Kafka key, e.g. a learnerId (keeps messages with the same key in order)
     * @param aggregateType what it is about, e.g. "LessonProgress" (for debugging and dashboards)
     * @param aggregateId   the id of that thing
     * @param eventType     e.g. "LessonCompleted"
     * @param payload       the payload record
     * @return the new event's id
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID append(String topic, Object key, String aggregateType, Object aggregateId,
            String eventType, Object payload) {
        EventEnvelope envelope = json.wrap(eventType, payload, clock.instant());
        outbox.insert(envelope.eventId(), aggregateType, String.valueOf(aggregateId), eventType, topic,
                String.valueOf(key),
                json.write(envelope), envelope.occurredAt());
        return envelope.eventId();
    }
}
