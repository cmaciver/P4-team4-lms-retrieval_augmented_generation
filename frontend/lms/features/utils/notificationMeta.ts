import type { NotificationSummary } from "@/features/types/api.types";

/*
 * Shared notification metadata (M6): which category each notification type
 * belongs to, its label, and how rows are grouped by date.
 * Used by the inbox page, the inbox list and the bell in the top bar.
 */
export type NotificationCategory = "courses" | "assessments" | "reviews" | "announcements";

export const CATEGORIES: { id: NotificationCategory; label: string }[] = [
  { id: "courses", label: "Courses" },
  { id: "assessments", label: "Assessments" },
  { id: "reviews", label: "Reviews" },
  { id: "announcements", label: "Announcements" },
];

export const TYPE_META: Record<string, { label: string; category: NotificationCategory }> = {
  ENROLLED: { label: "Enrollment", category: "courses" },
  NEW_ENROLLMENT: { label: "New learner", category: "courses" },
  COURSE_COMPLETED: { label: "Course completed", category: "courses" },
  COURSE_PUBLISHED: { label: "Course published", category: "courses" },
  ASSESSMENT_PASSED: { label: "Assessment", category: "assessments" },
  ASSESSMENT_FAILED: { label: "Assessment", category: "assessments" },
  REVIEW_SUBMITTED: { label: "Review to moderate", category: "reviews" },
  REVIEW_APPROVED: { label: "Review approved", category: "reviews" },
  REVIEW_REJECTED: { label: "Review rejected", category: "reviews" },
  ANNOUNCEMENT: { label: "Announcement", category: "announcements" },
  ENROLLMENT_REJECTED: { label: "Enrollment not completed", category: "courses" },
  COURSE_ARCHIVED: { label: "Course archived", category: "courses" },
};

export function categoryOf(n: Pick<NotificationSummary, "type">): NotificationCategory {
  return TYPE_META[n.type]?.category ?? "announcements";
}

export function typeLabel(type: string): string {
  return TYPE_META[type]?.label ?? type.charAt(0) + type.slice(1).toLowerCase().replaceAll("_", " ");
}

const REASONS: Record<string, string> = {
  COURSE_NOT_FOUND: "the course no longer exists",
  COURSE_NOT_PUBLISHED: "the course isn't open for enrollment",
  TIMEOUT: "the course check took too long",
};

export function plainMessage(message: string): string {
  return message.replace(/ \(([A-Z_]+)\)\.$/, (code, reason: string) => (REASONS[reason] ? `: ${REASONS[reason]}.` : code));
}

export function isArchived(n: Pick<NotificationSummary, "status">): boolean {
  return n.status === "ARCHIVED";
}

/* ---------- date grouping ---------- */

export type NotificationGroup = { label: string; items: NotificationSummary[] };

function startOfDay(d: Date): number {
  return new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
}

export function dateGroupLabel(iso: string, now: Date = new Date()): string {
  const days = Math.round((startOfDay(now) - startOfDay(new Date(iso))) / 86_400_000);
  if (days <= 0) return "Today";
  if (days === 1) return "Yesterday";
  if (days < 7) return "Earlier this week";
  if (days < 30) return "Earlier this month";
  return "Older";
}

/** Items must already be sorted; a new group starts whenever the label changes. */
export function groupByDate(items: NotificationSummary[]): NotificationGroup[] {
  const now = new Date();
  const groups: NotificationGroup[] = [];
  for (const n of items) {
    const label = dateGroupLabel(n.createdAt, now);
    const last = groups[groups.length - 1];
    if (last && last.label === label) last.items.push(n);
    else groups.push({ label, items: [n] });
  }
  return groups;
}
