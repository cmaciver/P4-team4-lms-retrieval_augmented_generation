package com.project3.lms.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SagaTimeout {

    private final EnrollmentService enrollmentService;
    private final int seconds;

    public SagaTimeout(EnrollmentService enrollmentService, @Value("${saga.timeout-seconds:30}") int seconds) {
        this.enrollmentService = enrollmentService;
        this.seconds = seconds;
    }

    @Scheduled(fixedDelayString = "${saga.timeout-check-ms:1000}")
    public void rejectStaleEnrollments() {
        enrollmentService.rejectPendingOlderThan(seconds);
    }
}
