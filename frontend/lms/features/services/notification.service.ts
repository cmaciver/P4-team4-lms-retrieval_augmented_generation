import { apiFetch } from "./api.client";
import type { NotificationSummary, PageResponse, ReportSummary } from "@/features/types/api.types";

// M6 - Notifications and the admin report.

export const fetchNotifications = (query: { unreadOnly?: boolean; includeArchived?: boolean; size?: number } = {}) =>
  apiFetch<PageResponse<NotificationSummary>>("/notifications", { query: { size: 50, ...query } });

export const fetchUnreadCount = () => apiFetch<{ unreadCount: number }>("/notifications/unread-count");

export const markNotificationRead = (id: number) => apiFetch<void>(`/notifications/${id}/read`, { method: "PATCH" });

export const markNotificationUnread = (id: number) => apiFetch<void>(`/notifications/${id}/unread`, { method: "PATCH" });

export const archiveNotification = (id: number) => apiFetch<void>(`/notifications/${id}/archive`, { method: "PATCH" });

export const markAllNotificationsRead = () => apiFetch<void>("/notifications/read-all", { method: "PATCH" });

export const fetchReportSummary = () => apiFetch<ReportSummary>("/admin/reports/summary");

/** Where clicking a notification should take you. */
export function notificationHref(n: NotificationSummary): string | null {
  if (!n.referenceId) return null;
  switch (n.referenceType) {
    case "COURSE":
      return `/courses/${n.referenceId}/overview`;
    case "ATTEMPT":
      return `/attempts/${n.referenceId}`;
    case "ASSESSMENT":
      return `/assessments/${n.referenceId}`;
    case "REVIEW":
      return "/admin/reviews";
    default:
      return null;
  }
}
