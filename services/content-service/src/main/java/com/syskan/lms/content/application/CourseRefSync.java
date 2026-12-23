package com.syskan.lms.content.application;

import com.syskan.lms.content.domain.CourseRef;
import com.syskan.lms.content.domain.CourseStatus;
import com.syskan.lms.content.domain.event.CourseArchived;
import com.syskan.lms.content.domain.event.CoursePublished;
import com.syskan.lms.content.domain.event.CourseUpdated;
import com.syskan.lms.content.domain.event.EventEnvelope;
import com.syskan.lms.content.domain.event.EventTypes;
import com.syskan.lms.content.infrastructure.messaging.EventJson;
import com.syskan.lms.content.infrastructure.messaging.ProcessedEvents;
import com.syskan.lms.content.infrastructure.persistence.CourseRefRepository;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies course.events to our local course copy (course_ref). */
@Service
public class CourseRefSync {

    private static final Logger log = LoggerFactory.getLogger(CourseRefSync.class);

    private final CourseRefRepository courses;
    private final ProcessedEvents processed;
    private final EventJson json;
    private final Clock clock;

    public CourseRefSync(CourseRefRepository courses, ProcessedEvents processed, EventJson json, Clock clock) {
        this.courses = courses;
        this.processed = processed;
        this.json = json;
        this.clock = clock;
    }

    @Transactional
    public void handle(EventEnvelope event) {
        if (!processed.markIfFirst(event.eventId())) {
            log.debug("Skipping duplicate {} {}", event.eventType(), event.eventId());
            return;
        }
        switch (event.eventType()) {
            case EventTypes.COURSE_PUBLISHED -> published(json.payload(event, CoursePublished.class));
            case EventTypes.COURSE_CREATED, EventTypes.COURSE_UPDATED -> updated(json.payload(event, CourseUpdated.class));
            case EventTypes.COURSE_ARCHIVED -> archived(json.payload(event, CourseArchived.class));
            default -> log.debug("Ignoring {} on course.events", event.eventType());
        }
    }

    private void published(CoursePublished payload) {
        courses.findById(payload.courseId()).ifPresentOrElse(
                course -> course.publish(payload.trainerId(), payload.title(), clock.instant()),
                () -> courses.save(CourseRef.create(payload.courseId(), payload.trainerId(), payload.title(),
                        CourseStatus.PUBLISHED, clock.instant())));
    }

    /**
     * Title or trainer changed. A course we have not seen yet is a draft: we copy it so its trainer
     * can start adding modules before publishing (as in P2).
     */
    private void updated(CourseUpdated payload) {
        courses.findById(payload.courseId()).ifPresentOrElse(
                course -> course.update(payload.trainerId(), payload.title(), clock.instant()),
                () -> courses.save(CourseRef.create(payload.courseId(), payload.trainerId(), payload.title(),
                        CourseStatus.DRAFT, clock.instant())));
    }

    private void archived(CourseArchived payload) {
        courses.findById(payload.courseId()).ifPresentOrElse(
                course -> course.archive(clock.instant()),
                () -> log.info("CourseArchived for unknown course {}; ignored", payload.courseId()));
    }
}
