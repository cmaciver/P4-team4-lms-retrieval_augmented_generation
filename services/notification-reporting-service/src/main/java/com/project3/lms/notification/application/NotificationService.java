package com.project3.lms.notification.application;

import com.project3.lms.notification.api.dto.NotificationSummary;
import com.project3.lms.notification.api.dto.PageResponse;
import com.project3.lms.notification.api.dto.UnreadCountResponse;
import com.project3.lms.notification.common.ForbiddenActionException;
import com.project3.lms.notification.common.ResourceNotFoundException;
import com.project3.lms.notification.domain.Notification;
import com.project3.lms.notification.domain.NotificationStatus;
import com.project3.lms.notification.domain.NotificationType;
import com.project3.lms.notification.infrastructure.persistence.NotificationRepository;
import com.project3.lms.notification.infrastructure.persistence.UserProjectionRepository;
import com.project3.lms.notification.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Set;

/**
 * M6 - Notifications. The event consumers call notifyUser(...) / notifyAdmins(...) when something happens
 * elsewhere in the LMS; users read their own through the API.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class NotificationService {

    public static final String REF_COURSE = "COURSE";
    public static final String REF_ASSESSMENT = "ASSESSMENT";
    public static final String REF_ATTEMPT = "ATTEMPT";
    public static final String REF_REVIEW = "REVIEW";

    static final String ROLE_ADMIN = "ADMIN";
    static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository notificationRepository;
    private final UserProjectionRepository users;
    private final CurrentUserService currentUser;

    // ---------- creating (called by the event consumers) ----------

    /** Creates one notification. A replayed event (same source event, recipient and type) creates nothing. */
    public void notifyUser(String recipientId, NotificationType type, String title, String message,
                           String referenceType, String referenceId, String sourceEventId) {
        if (sourceEventId != null
                && notificationRepository.existsBySourceEventIdAndRecipientIdAndType(sourceEventId, recipientId, type)) {
            return;
        }
        notificationRepository.save(Notification.builder()
                .recipientId(recipientId)
                .type(type)
                .title(title)
                .message(message)
                .referenceType(referenceType)
                .referenceId(referenceId)
                .sourceEventId(sourceEventId)
                .build());
    }

    /** Sends the same notification to every admin. */
    public void notifyAdmins(NotificationType type, String title, String message,
                             String referenceType, String referenceId, String sourceEventId) {
        for (String adminId : users.findUserIdsByRole(ROLE_ADMIN)) {
            notifyUser(adminId, type, title, message, referenceType, referenceId, sourceEventId);
        }
    }

    // ---------- GET /api/v1/notifications ----------
    @Transactional(readOnly = true)
    public PageResponse<NotificationSummary> listMine(boolean unreadOnly, boolean includeArchived, int page, int size) {
        String me = currentUser.requireUserId();
        Set<NotificationStatus> statuses = unreadOnly
                ? EnumSet.of(NotificationStatus.UNREAD)
                : includeArchived ? EnumSet.allOf(NotificationStatus.class)
                : EnumSet.of(NotificationStatus.UNREAD, NotificationStatus.READ);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Page<Notification> result = notificationRepository.findByRecipientIdAndStatusIn(
                me, statuses, PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return PageResponse.of(result, NotificationSummary::from);
    }

    // ---------- PATCH /api/v1/notifications/{id}/read ----------
    public void markRead(Long id) {
        setStatus(id, NotificationStatus.READ);
    }

    // ---------- PATCH /api/v1/notifications/{id}/unread (extra) ----------
    public void markUnread(Long id) {
        setStatus(id, NotificationStatus.UNREAD);
    }

    // ---------- PATCH /api/v1/notifications/{id}/archive (extra) ----------
    public void archive(Long id) {
        setStatus(id, NotificationStatus.ARCHIVED);
    }

    // ---------- PATCH /api/v1/notifications/read-all ----------
    public void markAllRead() {
        notificationRepository.markAllRead(currentUser.requireUserId());
    }

    // ---------- GET /api/v1/notifications/unread-count ----------
    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount() {
        String me = currentUser.requireUserId();
        return new UnreadCountResponse(notificationRepository.countByRecipientIdAndStatus(me, NotificationStatus.UNREAD));
    }

    private void setStatus(Long id, NotificationStatus status) {
        String me = currentUser.requireUserId();
        Notification n = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification " + id + " not found."));
        if (!n.getRecipientId().equals(me)) {
            throw new ForbiddenActionException("That notification belongs to someone else.");
        }
        n.setStatus(status);
    }
}
