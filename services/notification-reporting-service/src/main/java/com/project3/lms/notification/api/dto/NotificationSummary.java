package com.project3.lms.notification.api.dto;

import com.project3.lms.notification.domain.Notification;
import com.project3.lms.notification.domain.NotificationStatus;

import java.time.Instant;

// One item of GET /api/v1/notifications
public record NotificationSummary(
        Long notificationId,
        String type,            // e.g. REVIEW_APPROVED
        String title,
        String message,
        String status,          // UNREAD | READ | ARCHIVED
        boolean read,
        String referenceType,   // COURSE | ASSESSMENT | ATTEMPT | REVIEW (what the notification links to)
        String referenceId,     // was a number in the monolith; ids are now opaque strings (UUIDs in P3)
        Instant createdAt
) {
    public static NotificationSummary from(Notification n) {
        return new NotificationSummary(n.getId(), n.getType().name(), n.getTitle(), n.getMessage(),
                n.getStatus().name(), n.getStatus() != NotificationStatus.UNREAD,
                n.getReferenceType(), n.getReferenceId(), n.getCreatedAt());
    }
}
