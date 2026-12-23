package com.syskan.lms.content;

import com.syskan.lms.content.domain.event.Topics;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.kafka.KafkaContainer;

/**
 * Base class for integration tests: a real, throwaway MySQL 8.4 and Kafka in Docker.
 * The containers start once and are shared by every test class (the Spring context is cached too),
 * so tests use fresh random ids instead of cleaning tables. Docker must be running.
 * Tests never contact the config server or Eureka.
 */
@SpringBootTest(properties = {
        "spring.cloud.config.enabled=false",
        "eureka.client.enabled=false",
        "app.messaging.enabled=true",
        "app.saga.initialize-progress.enabled=true",
        "app.messaging.partitions=1",
        "app.messaging.consumer-retry-interval-ms=100",
        "app.messaging.outbox-polling-interval-ms=200",
        "lms.jwt.secret=" + TestTokens.SECRET
})
@AutoConfigureMockMvc
@Import(IntegrationTest.OtherTeamsTopics.class)
public abstract class IntegrationTest {

    @ServiceConnection
    protected static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4");

    @ServiceConnection
    protected static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.1");

    static {
        mysql.start();
        kafka.start();
    }

    /** In the real system other teams create these topics; in tests we create them ourselves. */
    @TestConfiguration
    static class OtherTeamsTopics {

        @Bean
        KafkaAdmin.NewTopics otherTeamsTopics() {
            return new KafkaAdmin.NewTopics(
                    TopicBuilder.name(Topics.COURSE_EVENTS).partitions(1).replicas(1).build(),
                    TopicBuilder.name(Topics.ENROLLMENT_EVENTS).partitions(1).replicas(1).build(),
                    TopicBuilder.name(Topics.PROGRESS_COMMANDS).partitions(1).replicas(1).build());
        }
    }
}
