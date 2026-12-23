
package com.project3.lms.infrastructure.messaging.kafka.event;

import java.util.UUID;

public record EnrollmentEventPayload(
        Long enrollmentId,
        UUID learnerId,
        Long courseId
) {
}
