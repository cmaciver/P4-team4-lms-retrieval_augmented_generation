package com.syskan.lms.content.infrastructure.messaging;

import com.syskan.lms.content.application.CourseRefSync;
import com.syskan.lms.content.domain.event.Topics;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Reads course.events and keeps course_ref up to date. */
@Component
public class CourseEventsListener {

    private final EventJson json;
    private final CourseRefSync sync;

    public CourseEventsListener(EventJson json, CourseRefSync sync) {
        this.json = json;
        this.sync = sync;
    }

    @KafkaListener(id = "content-course-events", topics = Topics.COURSE_EVENTS)
    public void onMessage(String message) {
        sync.handle(json.read(message));
    }
}
