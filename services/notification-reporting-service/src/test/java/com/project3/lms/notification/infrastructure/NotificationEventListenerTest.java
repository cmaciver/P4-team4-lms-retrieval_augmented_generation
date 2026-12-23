
package com.project3.lms.notification.infrastructure;

import com.project3.lms.notification.application.EventEnvelope;
import com.project3.lms.notification.application.NotificationEventProcessor;
import com.project3.lms.notification.infrastructure.kafka.NotificationEventListener;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationEventListenerTest {

    @Mock
    NotificationEventProcessor processor;

    @Mock
    Acknowledgment acknowledgment;

    @Test
    void validMessageIsHandedToTheProcessorAndAcknowledged() {
        NotificationEventListener listener =
                new NotificationEventListener(processor);

        EventEnvelope envelope = new EventEnvelope(
                "7f3c2a1e",
                "EnrolmentConfirmed",
                Map.of(
                        "enrollmentId", "en1",
                        "learnerId", "l1",
                        "courseId", "c1",
                        "extra", "ignored"
                )
        );

        listener.onMessage(envelope, acknowledgment);

        ArgumentCaptor<EventEnvelope> captor =
                ArgumentCaptor.forClass(EventEnvelope.class);

        verify(processor).process(captor.capture());
        verify(acknowledgment).acknowledge();

        assertThat(captor.getValue().eventId()).isEqualTo("7f3c2a1e");
        assertThat(captor.getValue().eventType()).isEqualTo("EnrolmentConfirmed");
        assertThat(captor.getValue().text("learnerId")).isEqualTo("l1");
    }

    @Test
    void processorFailureDoesNotAcknowledgeMessage() {
        NotificationEventListener listener =
                new NotificationEventListener(processor);

        EventEnvelope envelope = new EventEnvelope(
                "7f3c2a1e",
                "EnrolmentConfirmed",
                Map.of("learnerId", "l1")
        );

        doThrow(new RuntimeException("Processing failed"))
                .when(processor).process(envelope);

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> listener.onMessage(envelope, acknowledgment)
        ).isInstanceOf(RuntimeException.class);

        verify(processor).process(envelope);
        verify(acknowledgment, never()).acknowledge();
    }
}
