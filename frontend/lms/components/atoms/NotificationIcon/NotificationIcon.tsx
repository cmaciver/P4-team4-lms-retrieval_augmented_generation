import type { ReactNode } from "react";
import type { NotificationCategory } from "@/features/utils/notificationMeta";
import styles from "./NotificationIcon.module.css";

/* ATOM: NotificationIcon (M6) — a small tinted icon for a notification category. */
const GLYPHS: Record<NotificationCategory, ReactNode> = {
  courses: (
    <>
      <path d="M4 5.5A1.5 1.5 0 0 1 5.5 4H20v14H5.5A1.5 1.5 0 0 0 4 19.5z" />
      <path d="M4 19.5A1.5 1.5 0 0 0 5.5 21H20" />
    </>
  ),
  assessments: (
    <>
      <path d="M9 11l3 3 8-8" />
      <path d="M20 12v7a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h9" />
    </>
  ),
  reviews: <path d="M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z" />,
  announcements: (
    <>
      <path d="M3 11v2a1 1 0 0 0 1 1h2l5 4V6L6 10H4a1 1 0 0 0-1 1z" />
      <path d="M15.5 8.5a5 5 0 0 1 0 7" />
    </>
  ),
};

export function NotificationIcon({ category }: { category: NotificationCategory }) {
  return (
    <span className={styles.icon} data-category={category} aria-hidden>
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
        {GLYPHS[category]}
      </svg>
    </span>
  );
}
