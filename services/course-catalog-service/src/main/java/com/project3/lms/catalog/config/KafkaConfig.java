package com.project3.lms.catalog.config;

import java.util.stream.Stream;

import com.project3.lms.catalog.infrastructure.messaging.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.FixedBackOff;
import com.fasterxml.jackson.core.JacksonException;

@Configuration
@EnableScheduling
class KafkaConfig {

    @Bean
    NewTopics topics(@Value("${app.kafka.partitions}") int partitions) {
        return new NewTopics(Stream.of(Topics.COURSE_EVENTS, Topics.VALIDATION_COMMANDS, Topics.VALIDATION_REPLIES,
                        Topics.ENROLLMENT_EVENTS, Topics.REVIEW_EVENTS)
                .distinct()
                .flatMap(topic -> Stream.of(topic, topic + Topics.DEAD_LETTER_SUFFIX))
                .map(topic -> TopicBuilder.name(topic).partitions(partitions).build())
                .toArray(NewTopic[]::new));
    }

    /** Retry three times then send to DLT. */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafka) {
        var setAside = new DeadLetterPublishingRecoverer(kafka,
                (message, e) -> new TopicPartition(message.topic() + Topics.DEAD_LETTER_SUFFIX, message.partition()));
        var handler = new DefaultErrorHandler(setAside, new FixedBackOff(1_000, 3));
        // bad messages will never succeed
        handler.addNotRetryableExceptions(JacksonException.class, IllegalArgumentException.class);
        return handler;
    }
}
