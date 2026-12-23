package com.project3.lms.notification.application;

import com.project3.lms.notification.api.dto.PageResponse;
import com.project3.lms.notification.api.dto.NotificationSummary;
import com.project3.lms.notification.common.ForbiddenActionException;
import com.project3.lms.notification.common.ResourceNotFoundException;
import com.project3.lms.notification.domain.Notification;
import com.project3.lms.notification.domain.NotificationStatus;
import com.project3.lms.notification.domain.NotificationType;
import com.project3.lms.notification.infrastructure.persistence.NotificationRepository;
import com.project3.lms.notification.infrastructure.persistence.UserProjectionRepository;
import com.project3.lms.notification.security.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock NotificationRepository repository;
    @Mock UserProjectionRepository users;
    @Mock CurrentUserService currentUser;
    @Captor ArgumentCaptor<Collection<NotificationStatus>> statuses;
    @Captor ArgumentCaptor<Pageable> pageable;
    @Captor ArgumentCaptor<Notification> saved;

    NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, users, currentUser);
    }

    private static Notification notification(long id, String recipient, NotificationStatus status) {
        return Notification.builder().id(id).recipientId(recipient).type(NotificationType.ENROLLED)
                .title("Enrolled").message("msg").status(status).referenceType("COURSE").referenceId("c1")
                .createdAt(Instant.parse("2026-12-10T10:00:00Z")).build();
    }

    // ---------- listing ----------

    @Test
    void listMineDefaultsToUnreadAndReadNewestFirst() {
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.findByRecipientIdAndStatusIn(eq("u1"), any(), any()))
                .thenReturn(new PageImpl<>(List.of(notification(1, "u1", NotificationStatus.UNREAD)), PageRequest.of(0, 20), 1));

        PageResponse<NotificationSummary> page = service.listMine(false, false, 0, 20);

        verify(repository).findByRecipientIdAndStatusIn(eq("u1"), statuses.capture(), pageable.capture());
        assertThat(statuses.getValue()).containsExactlyInAnyOrder(NotificationStatus.UNREAD, NotificationStatus.READ);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        assertThat(page.totalElements()).isEqualTo(1);
        NotificationSummary item = page.content().get(0);
        assertThat(item.notificationId()).isEqualTo(1L);
        assertThat(item.type()).isEqualTo("ENROLLED");
        assertThat(item.read()).isFalse();
        assertThat(item.referenceId()).isEqualTo("c1");
    }

    @Test
    void listMineUnreadOnly() {
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.findByRecipientIdAndStatusIn(eq("u1"), any(), any())).thenReturn(new PageImpl<>(List.of()));

        service.listMine(true, true, 0, 20);

        verify(repository).findByRecipientIdAndStatusIn(eq("u1"), statuses.capture(), any());
        assertThat(statuses.getValue()).containsExactly(NotificationStatus.UNREAD);
    }

    @Test
    void listMineIncludeArchived() {
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.findByRecipientIdAndStatusIn(eq("u1"), any(), any())).thenReturn(new PageImpl<>(List.of()));

        service.listMine(false, true, 0, 20);

        verify(repository).findByRecipientIdAndStatusIn(eq("u1"), statuses.capture(), any());
        assertThat(statuses.getValue()).containsExactlyInAnyOrder(NotificationStatus.values());
    }

    @Test
    void listMineClampsPageAndSize() {
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.findByRecipientIdAndStatusIn(eq("u1"), any(), any())).thenReturn(new PageImpl<>(List.of()));

        service.listMine(false, false, -3, 5000);

        verify(repository).findByRecipientIdAndStatusIn(eq("u1"), any(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(NotificationService.MAX_PAGE_SIZE);
    }

    @Test
    void listMineSizeNeverBelowOne() {
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.findByRecipientIdAndStatusIn(eq("u1"), any(), any())).thenReturn(new PageImpl<>(List.of()));

        service.listMine(false, false, 0, 0);

        verify(repository).findByRecipientIdAndStatusIn(eq("u1"), any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(1);
    }

    // ---------- status changes ----------

    @Test
    void markReadUnreadAndArchiveChangeStatus() {
        Notification n = notification(7, "u1", NotificationStatus.UNREAD);
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.findById(7L)).thenReturn(Optional.of(n));

        service.markRead(7L);
        assertThat(n.getStatus()).isEqualTo(NotificationStatus.READ);
        service.markUnread(7L);
        assertThat(n.getStatus()).isEqualTo(NotificationStatus.UNREAD);
        service.archive(7L);
        assertThat(n.getStatus()).isEqualTo(NotificationStatus.ARCHIVED);
    }

    @Test
    void markReadUnknownNotificationIs404() {
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void markReadSomeoneElsesNotificationIs403() {
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.findById(7L)).thenReturn(Optional.of(notification(7, "someone-else", NotificationStatus.UNREAD)));

        assertThatThrownBy(() -> service.markRead(7L)).isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void markAllReadUsesCallersId() {
        when(currentUser.requireUserId()).thenReturn("u1");

        service.markAllRead();

        verify(repository).markAllRead("u1");
    }

    @Test
    void unreadCountCountsOnlyUnread() {
        when(currentUser.requireUserId()).thenReturn("u1");
        when(repository.countByRecipientIdAndStatus("u1", NotificationStatus.UNREAD)).thenReturn(4L);

        assertThat(service.unreadCount().unreadCount()).isEqualTo(4L);
    }

    // ---------- creating ----------

    @Test
    void notifyUserSavesUnreadNotification() {
        service.notifyUser("u1", NotificationType.ENROLLED, "Title", "Body", "COURSE", "c1", "evt-1");

        verify(repository).save(saved.capture());
        Notification n = saved.getValue();
        assertThat(n.getRecipientId()).isEqualTo("u1");
        assertThat(n.getType()).isEqualTo(NotificationType.ENROLLED);
        assertThat(n.getStatus()).isEqualTo(NotificationStatus.UNREAD);
        assertThat(n.getReferenceType()).isEqualTo("COURSE");
        assertThat(n.getReferenceId()).isEqualTo("c1");
        assertThat(n.getSourceEventId()).isEqualTo("evt-1");
    }

    @Test
    void notifyUserSkipsReplayedEvent() {
        when(repository.existsBySourceEventIdAndRecipientIdAndType("evt-1", "u1", NotificationType.ENROLLED)).thenReturn(true);

        service.notifyUser("u1", NotificationType.ENROLLED, "Title", "Body", "COURSE", "c1", "evt-1");

        verify(repository, never()).save(any());
    }

    @Test
    void notifyUserWithoutSourceEventAlwaysSaves() {
        service.notifyUser("u1", NotificationType.ANNOUNCEMENT, "Title", "Body", null, null, null);

        verify(repository).save(any(Notification.class));
        verify(repository, never()).existsBySourceEventIdAndRecipientIdAndType(any(), any(), any());
    }

    @Test
    void notifyAdminsFansOutToEveryAdmin() {
        when(users.findUserIdsByRole("ADMIN")).thenReturn(List.of("a1", "a2"));

        service.notifyAdmins(NotificationType.COURSE_PUBLISHED, "T", "M", "COURSE", "c1", "evt-2");

        verify(repository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Notification::getRecipientId).containsExactly("a1", "a2");
    }
}
