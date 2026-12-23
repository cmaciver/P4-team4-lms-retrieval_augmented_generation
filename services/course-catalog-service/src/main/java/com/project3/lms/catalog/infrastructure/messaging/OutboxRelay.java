package com.project3.lms.catalog.infrastructure.messaging;

import java.nio.charset.StandardCharsets;

import org.apache.kafka.clients.producer.ProducerRecord;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Sends saved events to Kafka. */
@Component
class OutboxRelay {

    private record Waiting(String id, String topic, String messageKey, String body, String traceparent) {
    }

    private final JdbcClient db;
    private final KafkaTemplate<String, String> kafka;

    OutboxRelay(JdbcClient db, KafkaTemplate<String, String> kafka) {
        this.db = db;
        this.kafka = kafka;
    }

    @Scheduled(initialDelayString = "${app.outbox.poll-interval}", fixedDelayString = "${app.outbox.poll-interval}")
    @Transactional
    void sendWaitingEvents() {
        if (db.sql("select id from outbox_lock where id = 1 for update skip locked").query(Integer.class).optional().isEmpty()) {
            return;
        }
        db.sql("select id, topic, message_key, body, traceparent from outbox_event where sent_at is null order by seq limit 100")
                .query(Waiting.class).list()
                .forEach(event -> {
                    var message = new ProducerRecord<>(event.topic(), event.messageKey(), event.body());
                    if (event.traceparent() != null) {
                        message.headers().add("traceparent", event.traceparent().getBytes(StandardCharsets.UTF_8));
                    }
                    kafka.send(message).join();
                    db.sql("update outbox_event set sent_at = utc_timestamp(6) where id = ?").param(event.id()).update();
                });
    }
}
