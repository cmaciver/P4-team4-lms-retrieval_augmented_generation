package com.syskan.lms.content.infrastructure.messaging;

import com.syskan.lms.content.config.MessagingProperties;
import com.syskan.lms.content.infrastructure.messaging.OutboxRepository.PendingMessage;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Every second, sends unsent outbox rows to Kafka (oldest first) and marks them sent.
 * If Kafka is down, it stops at the first failure and tries again next time, so nothing is lost
 * and order is kept. A crash between "sent" and "marked" can send a row twice; consumers skip
 * duplicates by eventId, so that is safe.
 */
@Component
@ConditionalOnProperty(name = "app.messaging.enabled", havingValue = "true")
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository outbox;
    private final KafkaOperations<String, String> kafka;
    private final TransactionOperations tx;
    private final Clock clock;
    private final MessagingProperties props;

    public OutboxRelay(OutboxRepository outbox, KafkaOperations<String, String> kafka, TransactionOperations tx,
            Clock clock, MessagingProperties props) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.tx = tx;
        this.clock = clock;
        this.props = props;
    }

    @Scheduled(fixedDelayString = "${app.messaging.outbox-polling-interval-ms:1000}")
    public void run() {
        publishPending();
    }

    /** Sends one batch. Returns how many messages were sent. */
    public int publishPending() {
        Integer sent = tx.execute(status -> publishBatch());
        return sent == null ? 0 : sent;
    }

    private int publishBatch() {
        List<PendingMessage> batch = outbox.lockOldestUnpublished(props.outboxBatchSize());
        int sent = 0;
        for (PendingMessage message : batch) {
            if (!send(message)) {
                break;
            }
            outbox.markPublished(message.id(), clock.instant());
            sent++;
        }
        if (sent > 0) {
            log.debug("Outbox relay sent {} of {} messages", sent, batch.size());
        }
        return sent;
    }

    private boolean send(PendingMessage message) {
        try {
            kafka.send(message.topic(), message.key(), message.value())
                    .get(props.sendTimeoutMs(), TimeUnit.MILLISECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Outbox relay interrupted; will retry {} later", message.id());
            return false;
        } catch (ExecutionException | TimeoutException e) {
            log.warn("Could not send outbox message {} to {}; will retry: {}", message.id(), message.topic(),
                    e.getMessage());
            return false;
        }
    }
}
