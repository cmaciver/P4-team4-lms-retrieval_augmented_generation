"use client";

import Link from "next/link";
import type { NotificationSummary } from "@/features/types/api.types";
import { notificationHref } from "@/features/services/notification.service";
import {
  categoryOf,
  isArchived,
  typeLabel,
  plainMessage,
  type NotificationGroup,
} from "@/features/utils/notificationMeta";
import { Button } from "@/components/atoms/Button/Button";
import { NotificationIcon } from "@/components/atoms/NotificationIcon/NotificationIcon";
import { timeAgo } from "@/features/utils/format";
import styles from "./NotificationList.module.css";

/*
 * ORGANISM: NotificationList (M6) — the inbox rows, grouped by date, with a
 * checkbox for bulk actions and read / unread / archive actions per row.
 */
type Props = {
  groups: NotificationGroup[];
  selected: Set<number>;
  onSelect: (id: number, checked: boolean) => void;
  onOpen: (n: NotificationSummary) => void;
  onToggleRead: (n: NotificationSummary) => void;
  onArchive: (n: NotificationSummary) => void;
};

export function NotificationList({ groups, selected, onSelect, onOpen, onToggleRead, onArchive }: Props) {
  return (
    <div className={styles.list}>
      {groups.map((group) => (
        <section key={group.label} aria-label={group.label}>
          <h2 className={styles.groupHeading}>{group.label}</h2>
          <ul className={styles.rows}>
            {group.items.map((n) => {
              const href = notificationHref(n);
              const archived = isArchived(n);
              const isSelected = selected.has(n.notificationId);
              return (
                <li
                  key={n.notificationId}
                  className={styles.row}
                  data-unread={!n.read || undefined}
                  data-selected={isSelected || undefined}
                >
                  <div className={styles.check}>
                    {!archived && (
                      <input
                        type="checkbox"
                        checked={isSelected}
                        onChange={(e) => onSelect(n.notificationId, e.target.checked)}
                        aria-label={`Select "${n.title}"`}
                      />
                    )}
                  </div>
                  <span className={styles.dot} aria-hidden />
                  <NotificationIcon category={categoryOf(n)} />
                  <div className={styles.body}>
                    <p className={styles.type}>
                      {typeLabel(n.type)}
                      {!n.read && <span className={styles.srOnly}> (unread)</span>}
                    </p>
                    {href ? (
                      <Link href={href} className={styles.title} onClick={() => onOpen(n)}>
                        {n.title}
                      </Link>
                    ) : (
                      <p className={styles.title}>{n.title}</p>
                    )}
                    {n.message && <p className={styles.message}>{plainMessage(n.message)}</p>}
                    <p className={styles.time}>{timeAgo(n.createdAt)}</p>
                  </div>
                  {!archived && (
                    <div className={styles.actions}>
                      <Button size="sm" variant="ghost" onClick={() => onToggleRead(n)}>
                        {n.read ? "Mark unread" : "Mark read"}
                      </Button>
                      <Button size="sm" variant="ghost" onClick={() => onArchive(n)}>
                        Archive
                      </Button>
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        </section>
      ))}
    </div>
  );
}
