
package com.project3.lms.notification.infrastructure.kafka;

import com.project3.lms.notification.application.EventEnvelope;
import com.project3.lms.notification.application.NotificationEventProcessor;

import lombok.RequiredArgsConstructor;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * Consumes every LMS topic this service cares about.
 * All topics share the same event envelope.
 */
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

    private final NotificationEventProcessor processor;

    @KafkaListener(
        topics = {
            "${app.kafka.topics.enrollment:enrollment.events}",
            "${app.kafka.topics.course:course.events}",
            "${app.kafka.topics.review:review.events}",
            "${app.kafka.topics.assessment:assessment.events}",
            "${app.kafka.topics.progress:progress.events}",
            "${app.kafka.topics.identity:identity.user.events}"
        },
        groupId = "${spring.kafka.consumer.group-id}",
        autoStartup = "${app.kafka.listeners-enabled:true}"
    )
    public void onMessage(EventEnvelope envelope, Acknowledgment ack) {

        processor.process(envelope);

        ack.acknowledge();
    }
}
