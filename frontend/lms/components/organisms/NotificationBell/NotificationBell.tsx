"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  fetchNotifications,
  fetchUnreadCount,
  markAllNotificationsRead,
  markNotificationRead,
  notificationHref,
} from "@/features/services/notification.service";
import type { NotificationSummary } from "@/features/types/api.types";
import { categoryOf, plainMessage } from "@/features/utils/notificationMeta";
import { NotificationIcon } from "@/components/atoms/NotificationIcon/NotificationIcon";
import { timeAgo } from "@/features/utils/format";
import styles from "./NotificationBell.module.css";

/*
 * ORGANISM: NotificationBell (M6) — the bell in the top bar.
 * Shows how many notifications are unread (checked every 30 seconds and on
 * every page change). Clicking it opens the latest eight, with an
 * All / Unread switch.
 */
type Filter = "all" | "unread";

export function NotificationBell() {
  const router = useRouter();
  const pathname = usePathname();
  const [unread, setUnread] = useState(0);
  const [open, setOpen] = useState(false);
  const [filter, setFilter] = useState<Filter>("all");
  const [items, setItems] = useState<NotificationSummary[] | null>(null);
  const boxRef = useRef<HTMLDivElement>(null);

  const refreshCount = useCallback(() => {
    fetchUnreadCount().then((r) => setUnread(r.unreadCount), () => {});
  }, []);

  useEffect(() => {
    refreshCount();
    const timer = setInterval(refreshCount, 30_000);
    return () => clearInterval(timer);
  }, [refreshCount, pathname]);

  // close when clicking outside or pressing Escape
  useEffect(() => {
    if (!open) return;
    const onClick = (e: MouseEvent) => {
      if (boxRef.current && !boxRef.current.contains(e.target as Node)) setOpen(false);
    };
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    document.addEventListener("mousedown", onClick);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onClick);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  const load = useCallback((f: Filter) => {
    setItems(null);
    fetchNotifications({ size: 8, unreadOnly: f === "unread" }).then(
      (page) => setItems(page.content),
      () => setItems([]),
    );
  }, []);

  function toggle() {
    const next = !open;
    setOpen(next);
    if (next) load(filter);
  }

  function changeFilter(f: Filter) {
    setFilter(f);
    load(f);
  }

  async function openItem(n: NotificationSummary) {
    if (!n.read) await markNotificationRead(n.notificationId).catch(() => {});
    setOpen(false);
    refreshCount();
    router.push(notificationHref(n) ?? "/inbox");
  }

  async function readAll() {
    await markAllNotificationsRead().catch(() => {});
    setItems((list) =>
      filter === "unread" ? [] : list?.map((n) => ({ ...n, read: true, status: "READ" })) ?? null,
    );
    setUnread(0);
  }

  return (
    <div className={styles.wrapper} ref={boxRef}>
      <button
        type="button"
        className={styles.bell}
        onClick={toggle}
        aria-label={unread ? `Notifications, ${unread} unread` : "Notifications"}
        aria-expanded={open}
      >
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
          <path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9" />
          <path d="M13.7 21a2 2 0 0 1-3.4 0" />
        </svg>
        {unread > 0 && <span className={styles.count}>{unread > 9 ? "9+" : unread}</span>}
      </button>

      {open && (
        <div className={styles.panel}>
          <div className={styles.panelHeader}>
            <strong>Notifications</strong>
            {unread > 0 && (
              <button type="button" className={styles.textButton} onClick={readAll}>
                Mark all read
              </button>
            )}
          </div>

          <div className={styles.filterTabs} role="tablist" aria-label="Show">
            {(["all", "unread"] as Filter[]).map((f) => (
              <button
                key={f}
                type="button"
                role="tab"
                aria-selected={filter === f}
                className={styles.filterTab}
                onClick={() => changeFilter(f)}
              >
                {f === "all" ? "All" : unread > 0 ? `Unread (${unread})` : "Unread"}
              </button>
            ))}
          </div>

          {items === null && <p className={styles.empty}>Loading…</p>}
          {items?.length === 0 && (
            <p className={styles.empty}>{filter === "unread" ? "No unread notifications." : "You're all caught up."}</p>
          )}
          <ul className={styles.list}>
            {items?.map((n) => (
              <li key={n.notificationId}>
                <button
                  type="button"
                  className={`${styles.item} ${styles.itemWithIcon}`}
                  data-unread={!n.read || undefined}
                  onClick={() => openItem(n)}
                >
                  <NotificationIcon category={categoryOf(n)} />
                  <span className={styles.itemBody}>
                    <span className={styles.itemTitle}>{n.title}</span>
                    {n.message && <span className={styles.itemText}>{plainMessage(n.message)}</span>}
                    <span className={styles.itemTime}>{timeAgo(n.createdAt)}</span>
                  </span>
                  {!n.read && <span className={styles.unreadDot} aria-label="Unread" />}
                </button>
              </li>
            ))}
          </ul>
          <Link href="/inbox" className={styles.viewAll} onClick={() => setOpen(false)}>
            View all in Inbox
          </Link>
        </div>
      )}
    </div>
  );
}
