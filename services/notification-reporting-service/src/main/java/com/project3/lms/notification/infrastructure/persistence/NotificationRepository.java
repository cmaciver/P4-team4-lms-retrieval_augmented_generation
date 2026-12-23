package com.project3.lms.notification.infrastructure.persistence;

import com.project3.lms.notification.domain.Notification;
import com.project3.lms.notification.domain.NotificationStatus;
import com.project3.lms.notification.domain.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByRecipientIdAndStatusIn(String recipientId, Collection<NotificationStatus> statuses, Pageable pageable);

    long countByRecipientIdAndStatus(String recipientId, NotificationStatus status);

    boolean existsBySourceEventIdAndRecipientIdAndType(String sourceEventId, String recipientId, NotificationType type);

    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE Notification n SET n.status = com.project3.lms.notification.domain.NotificationStatus.READ
        WHERE n.recipientId = :recipientId
        AND n.status = com.project3.lms.notification.domain.NotificationStatus.UNREAD
        """)
    int markAllRead(@Param("recipientId") String recipientId);
}
