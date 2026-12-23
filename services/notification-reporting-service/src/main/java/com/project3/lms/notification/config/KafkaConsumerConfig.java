package com.project3.lms.notification.config;

import com.project3.lms.notification.common.InvalidEventException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConsumerConfig {

    /**
     * Failed messages retry three times, one second apart, then are published to "<topic>.DLT" (HLD 3.4).
     * Malformed messages can never succeed, so they skip the retries.
     */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaOperations<?, ?> template) {
        DefaultErrorHandler handler = new DefaultErrorHandler(
                new DeadLetterPublishingRecoverer(template, (record, ex) -> deadLetterTopic(record)), new FixedBackOff(1000L, 3L));
        handler.addNotRetryableExceptions(InvalidEventException.class);
        return handler;
    }

    static TopicPartition deadLetterTopic(ConsumerRecord<?, ?> record) {
        return new TopicPartition(record.topic() + ".DLT", -1);
    }
}
