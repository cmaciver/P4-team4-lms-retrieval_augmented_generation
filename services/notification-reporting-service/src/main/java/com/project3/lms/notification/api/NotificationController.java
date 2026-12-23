package com.project3.lms.notification.api;

import com.project3.lms.notification.api.dto.NotificationSummary;
import com.project3.lms.notification.api.dto.PageResponse;
import com.project3.lms.notification.api.dto.ReportSummary;
import com.project3.lms.notification.api.dto.UnreadCountResponse;
import com.project3.lms.notification.application.NotificationService;
import com.project3.lms.notification.application.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

// M6 - Notifications & Reporting. Same endpoints as the monolith, now served under /api/v1 directly.
@Tag(name = "M6 Notifications & Reports")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final ReportService reportService;

    @Operation(summary = "The caller's notifications, newest first")
    @GetMapping("/notifications")
    public PageResponse<NotificationSummary> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                                  @RequestParam(defaultValue = "false") boolean includeArchived,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return notificationService.listMine(unreadOnly, includeArchived, page, size);
    }

    @Operation(summary = "Unread badge count")
    @GetMapping("/notifications/unread-count")
    public UnreadCountResponse unreadCount() {
        return notificationService.unreadCount();
    }

    @Operation(summary = "Mark one notification read")
    @PatchMapping("/notifications/{id}/read")
    public ResponseEntity<Void> read(@PathVariable Long id) {
        notificationService.markRead(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Mark one notification unread (extra)")
    @PatchMapping("/notifications/{id}/unread")
    public ResponseEntity<Void> unread(@PathVariable Long id) {
        notificationService.markUnread(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Archive one notification (extra)")
    @PatchMapping("/notifications/{id}/archive")
    public ResponseEntity<Void> archive(@PathVariable Long id) {
        notificationService.archive(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Mark all of the caller's notifications read")
    @PatchMapping("/notifications/read-all")
    public ResponseEntity<Void> readAll() {
        notificationService.markAllRead();
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Admin dashboard metrics")
    @GetMapping("/admin/reports/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ReportSummary summary() {
        return reportService.summary();
    }
}
