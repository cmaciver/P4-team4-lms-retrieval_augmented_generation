package com.project3.lms;

import com.project3.lms.infrastructure.messaging.kafka.config.KafkaConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaConfigTest {

    @Test
    void failedMessagesGoToTheTopicsDeadLetterTopic() {
        ConsumerRecord<String, String> record = new ConsumerRecord<>("course.events", 2, 7L, "1", "not json");

        assertThat(KafkaConfig.deadLetterTopic(record)).isEqualTo(new TopicPartition("course.events.DLT", -1));
    }
}
