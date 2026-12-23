package com.project3.lms.notification.config;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaConsumerConfigTest {

    @Test
    void failedMessagesGoToTheTeamDeadLetterTopic() {
        TopicPartition target = KafkaConsumerConfig.deadLetterTopic(new ConsumerRecord<>("enrollment.events", 2, 7L, "k", "v"));

        assertThat(target.topic()).isEqualTo("enrollment.events.DLT");
        assertThat(target.partition()).isEqualTo(-1);
    }
}
