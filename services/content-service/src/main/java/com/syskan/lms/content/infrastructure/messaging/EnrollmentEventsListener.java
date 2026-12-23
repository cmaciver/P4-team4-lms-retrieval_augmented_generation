package com.syskan.lms.content.infrastructure.messaging;

import com.syskan.lms.content.application.EnrolmentRefSync;
import com.syskan.lms.content.domain.event.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Reads enrollment.events and keeps enrolment_ref up to date. */
@Component
public class EnrollmentEventsListener {

    private final EventJson json;
    private final EnrolmentRefSync sync;

    public EnrollmentEventsListener(EventJson json, EnrolmentRefSync sync) {
        this.json = json;
        this.sync = sync;
    }

    @KafkaListener(id = "content-enrollment-events", topics = Topics.ENROLLMENT_EVENTS)
    public void onMessage(String message) {
        sync.handle(json.read(message));
    }
}
