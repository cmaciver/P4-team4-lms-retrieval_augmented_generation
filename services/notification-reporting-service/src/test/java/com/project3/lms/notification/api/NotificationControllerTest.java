package com.project3.lms.notification.api;

import com.project3.lms.notification.api.dto.NotificationSummary;
import com.project3.lms.notification.api.dto.PageResponse;
import com.project3.lms.notification.api.dto.ReportSummary;
import com.project3.lms.notification.api.dto.UnreadCountResponse;
import com.project3.lms.notification.application.NotificationService;
import com.project3.lms.notification.application.ReportService;
import com.project3.lms.notification.common.ForbiddenActionException;
import com.project3.lms.notification.common.GlobalExceptionHandler;
import com.project3.lms.notification.common.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Plain MockMvc (no Spring context): routing, parameter binding and error mapping. Security is covered separately. */
@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    @Mock NotificationService notificationService;
    @Mock ReportService reportService;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new NotificationController(notificationService, reportService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listPassesQueryParametersAndReturnsAPage() throws Exception {
        NotificationSummary item = new NotificationSummary(1L, "ENROLLED", "Enrolled", "msg", "UNREAD", false,
                "COURSE", "c1", Instant.parse("2026-12-10T10:00:00Z"));
        when(notificationService.listMine(true, false, 2, 5))
                .thenReturn(new PageResponse<>(List.of(item), 2, 5, 11, 3));

        mvc.perform(get("/api/v1/notifications").param("unreadOnly", "true").param("page", "2").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].notificationId").value(1))
                .andExpect(jsonPath("$.content[0].type").value("ENROLLED"))
                .andExpect(jsonPath("$.content[0].referenceId").value("c1"))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void unreadCount() throws Exception {
        when(notificationService.unreadCount()).thenReturn(new UnreadCountResponse(3));

        mvc.perform(get("/api/v1/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(3));
    }

    @Test
    void statusChangesReturn204() throws Exception {
        mvc.perform(patch("/api/v1/notifications/5/read")).andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/notifications/5/unread")).andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/notifications/5/archive")).andExpect(status().isNoContent());
        mvc.perform(patch("/api/v1/notifications/read-all")).andExpect(status().isNoContent());

        verify(notificationService).markRead(5L);
        verify(notificationService).markUnread(5L);
        verify(notificationService).archive(5L);
        verify(notificationService).markAllRead();
    }

    @Test
    void unknownNotificationIs404WithStandardErrorBody() throws Exception {
        doThrow(new ResourceNotFoundException("Notification 9 not found.")).when(notificationService).markRead(9L);

        mvc.perform(patch("/api/v1/notifications/9/read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Notification 9 not found."))
                .andExpect(jsonPath("$.path").value("/api/v1/notifications/9/read"));
    }

    @Test
    void someoneElsesNotificationIs403() throws Exception {
        doThrow(new ForbiddenActionException("That notification belongs to someone else.")).when(notificationService).archive(4L);

        mvc.perform(patch("/api/v1/notifications/4/archive"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void nonNumericIdIs400() throws Exception {
        mvc.perform(patch("/api/v1/notifications/abc/read"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void adminSummary() throws Exception {
        when(reportService.summary()).thenReturn(new ReportSummary(5, Map.of("ADMIN", 1L), 2, 4, 3, 1, 60, 4.5, 2, 6, 50, List.of()));

        mvc.perform(get("/api/v1/admin/reports/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(5))
                .andExpect(jsonPath("$.averageCourseRating").value(4.5))
                .andExpect(jsonPath("$.assessmentPassRate").value(50));
    }
}
