package com.syskan.lms.content.config;

import com.syskan.lms.content.domain.event.MalformedEventException;
import com.syskan.lms.content.domain.event.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Kafka wiring. Producer/consumer basics (acks, idempotence, group id) are in application.yml.
 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties(MessagingProperties.class)
public class KafkaConfig {

    /**
     * What happens when a listener throws: retry a few times, then park the message on
     * "&lt;topic&gt;.DLT" so the messages behind it keep flowing. Malformed messages skip the retries.
     * Spring Boot applies this to every @KafkaListener automatically.
     */
    @Bean
    CommonErrorHandler kafkaErrorHandler(KafkaOperations<?, ?> kafka, MessagingProperties props) {
        DeadLetterPublishingRecoverer toDeadLetter = new DeadLetterPublishingRecoverer(kafka,
                (record, ex) -> new TopicPartition(record.topic() + Topics.DLT_SUFFIX, -1));
        DefaultErrorHandler handler = new DefaultErrorHandler(toDeadLetter,
                new FixedBackOff(props.consumerRetryIntervalMs(), props.consumerRetries()));
        handler.addNotRetryableExceptions(MalformedEventException.class);
        return handler;
    }

    /**
     * Topics this service writes to (its own events and replies, and the dead-letter topics of
     * the topics it reads). Topics owned by other teams are created by them, not here.
     * Only created when spring.kafka.admin.auto-create is on (it follows app.messaging.enabled).
     */
    @Bean
    KafkaAdmin.NewTopics contentServiceTopics(MessagingProperties props) {
        return new KafkaAdmin.NewTopics(
                topic(Topics.PROGRESS_EVENTS, props),
                topic(Topics.COURSE_EVENTS + Topics.DLT_SUFFIX, props),
                topic(Topics.ENROLLMENT_EVENTS + Topics.DLT_SUFFIX, props),
                topic(Topics.PROGRESS_COMMANDS + Topics.DLT_SUFFIX, props));
    }

    private static NewTopic topic(String name, MessagingProperties props) {
        return TopicBuilder.name(name).partitions(props.partitions()).replicas(props.replicas()).build();
    }
}
