package com.project3.lms.identity.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KafkaTopicConfigTest {

    private final KafkaTopicConfig config = new KafkaTopicConfig();

    @Test
    void userEventsTopic_shouldHaveExpectedNamePartitionsAndReplicas() {
        NewTopic topic = config.userEventsTopic();

        assertThat(topic.name()).isEqualTo("identity.user.events");
        assertThat(topic.numPartitions()).isEqualTo(3);
        assertThat(topic.replicationFactor()).isEqualTo((short) 1);
    }

    @Test
    void userEventsTopic_shouldReturnNewInstanceEachCall() {
        NewTopic first = config.userEventsTopic();
        NewTopic second = config.userEventsTopic();

        assertThat(first).isNotSameAs(second);
        assertThat(first.name()).isEqualTo(second.name());
    }
}