"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import {
  archiveNotification,
  fetchNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  markNotificationUnread,
} from "@/features/services/notification.service";
import type { NotificationSummary } from "@/features/types/api.types";
import {
  CATEGORIES,
  categoryOf,
  groupByDate,
  isArchived,
  type NotificationCategory,
} from "@/features/utils/notificationMeta";
import { useApi } from "@/hooks/useApi";
import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { NotificationList } from "@/components/organisms/NotificationList/NotificationList";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { EmptyState } from "@/components/molecules/EmptyState/EmptyState";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./page.module.css";

/*
 * PAGE: /inbox — all of your notifications (M6). Everyone has one.
 * Loads everything once, then tabs, category filter, search, sort and bulk
 * actions all work on the loaded list, so switching views is instant.
 */
type Tab = "all" | "unread" | "archived";
type CategoryFilter = NotificationCategory | "all";
type Sort = "newest" | "oldest";

const PAGE_SIZE = 10;

export default function InboxPage() {
  return (
    <AppLayout>
      <Inbox />
    </AppLayout>
  );
}

function Inbox() {
  const [tab, setTab] = useState<Tab>("all");
  const [category, setCategory] = useState<CategoryFilter>("all");
  const [query, setQuery] = useState("");
  const [sort, setSort] = useState<Sort>("newest");
  const [selected, setSelected] = useState<Set<number>>(new Set());
  const [visible, setVisible] = useState(PAGE_SIZE);

  const { data, loading, error, reload, setData } = useApi(
    () => fetchNotifications({ includeArchived: true, size: 200 }),
    [],
  );
  const all = useMemo(() => data?.content ?? [], [data]);

  // a new view starts with nothing selected and the first page of rows
  useEffect(() => {
    setSelected(new Set());
    setVisible(PAGE_SIZE);
  }, [tab, category, query, sort]);

  /* ---------- derived lists ---------- */
  const counts = useMemo(() => {
    const active = all.filter((n) => !isArchived(n));
    return {
      all: active.length,
      unread: active.filter((n) => !n.read).length,
      archived: all.length - active.length,
    };
  }, [all]);

  const inTab = useMemo(
    () =>
      all.filter((n) => {
        if (tab === "archived") return isArchived(n);
        if (isArchived(n)) return false;
        return tab === "unread" ? !n.read : true;
      }),
    [all, tab],
  );

  const categoryCounts = useMemo(() => {
    const result: Record<CategoryFilter, number> = { all: inTab.length, courses: 0, assessments: 0, reviews: 0, announcements: 0 };
    inTab.forEach((n) => (result[categoryOf(n)] += 1));
    return result;
  }, [inTab]);

  const filtered = useMemo(() => {
    const text = query.trim().toLowerCase();
    const list = inTab.filter(
      (n) =>
        (category === "all" || categoryOf(n) === category) &&
        (!text || `${n.title} ${n.message ?? ""}`.toLowerCase().includes(text)),
    );
    const direction = sort === "newest" ? -1 : 1;
    return [...list].sort((a, b) => direction * (new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime()));
  }, [inTab, category, query, sort]);

  const shown = filtered.slice(0, visible);
  const groups = useMemo(() => groupByDate(shown), [shown]);
  const hasFilters = category !== "all" || query.trim() !== "";

  /* ---------- selection ---------- */
  const selectable = shown.filter((n) => !isArchived(n));
  const selectedItems = all.filter((n) => selected.has(n.notificationId));
  const allSelected = selectable.length > 0 && selectable.every((n) => selected.has(n.notificationId));
  const someSelected = selected.size > 0 && !allSelected;
  const selectAllRef = useRef<HTMLInputElement>(null);
  useEffect(() => {
    if (selectAllRef.current) selectAllRef.current.indeterminate = someSelected;
  }, [someSelected]);

  function select(id: number, checked: boolean) {
    setSelected((prev) => {
      const next = new Set(prev);
      if (checked) next.add(id);
      else next.delete(id);
      return next;
    });
  }

  function selectAll(checked: boolean) {
    setSelected(checked ? new Set(selectable.map((n) => n.notificationId)) : new Set());
  }

  /* ---------- changes: update the screen right away, then tell the server ---------- */
  function patchMany(ids: number[], changes: Partial<NotificationSummary>) {
    if (!data) return;
    const set = new Set(ids);
    setData({ ...data, content: data.content.map((n) => (set.has(n.notificationId) ? { ...n, ...changes } : n)) });
  }

  async function toggleRead(n: NotificationSummary) {
    patchMany([n.notificationId], { read: !n.read, status: n.read ? "UNREAD" : "READ" });
    await (n.read ? markNotificationUnread(n.notificationId) : markNotificationRead(n.notificationId)).catch(reload);
  }

  async function archive(n: NotificationSummary) {
    patchMany([n.notificationId], { read: true, status: "ARCHIVED" });
    select(n.notificationId, false);
    await archiveNotification(n.notificationId).catch(reload);
  }

  async function open(n: NotificationSummary) {
    if (n.read) return;
    patchMany([n.notificationId], { read: true, status: "READ" });
    await markNotificationRead(n.notificationId).catch(() => {});
  }

  async function bulk(action: "read" | "unread" | "archive") {
    const targets = selectedItems.filter((n) => (action === "read" ? !n.read : action === "unread" ? n.read : true));
    const ids = targets.map((n) => n.notificationId);
    if (action === "read") patchMany(ids, { read: true, status: "READ" });
    if (action === "unread") patchMany(ids, { read: false, status: "UNREAD" });
    if (action === "archive") patchMany(ids, { read: true, status: "ARCHIVED" });
    setSelected(new Set());
    const call =
      action === "read" ? markNotificationRead : action === "unread" ? markNotificationUnread : archiveNotification;
    await Promise.all(ids.map((id) => call(id))).catch(reload);
  }

  async function readAll() {
    await markAllNotificationsRead();
    reload();
  }

  function clearFilters() {
    setCategory("all");
    setQuery("");
  }

  const tabs: { id: Tab; label: string; count: number }[] = [
    { id: "all", label: "All", count: counts.all },
    { id: "unread", label: "Unread", count: counts.unread },
    { id: "archived", label: "Archived", count: counts.archived },
  ];

  return (
    <>
      <PageHeader
        title="Inbox"
        subtitle="Updates about your courses, assessments and reviews."
        actions={
          <Button onClick={readAll} disabled={counts.unread === 0}>
            Mark all as read
          </Button>
        }
      />

      <div className={styles.tabs} role="tablist" aria-label="Inbox views">
        {tabs.map((t) => (
          <button key={t.id} type="button" role="tab" aria-selected={tab === t.id} className={styles.tab} onClick={() => setTab(t.id)}>
            {t.label}
            {(t.id === "unread" ? t.count > 0 : t.count > 0 && t.id !== "all") && (
              <span className={styles.badge} data-accent={t.id === "unread" || undefined}>
                {t.count}
              </span>
            )}
          </button>
        ))}
      </div>

      {data && all.length > 0 && (
        <div className={styles.toolbar}>
          <div className={styles.searchRow}>
            <label className={styles.search}>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden>
                <circle cx="11" cy="11" r="7" />
                <path d="M20 20l-3.5-3.5" />
              </svg>
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search notifications"
                aria-label="Search notifications"
              />
            </label>
            <label className={styles.sort}>
              <span>Sort</span>
              <select value={sort} onChange={(e) => setSort(e.target.value as Sort)}>
                <option value="newest">Newest first</option>
                <option value="oldest">Oldest first</option>
              </select>
            </label>
          </div>

          <div className={styles.chips} role="group" aria-label="Filter by category">
            <button type="button" className={styles.chip} aria-pressed={category === "all"} onClick={() => setCategory("all")}>
              All types <span>{categoryCounts.all}</span>
            </button>
            {CATEGORIES.map((c) => (
              <button
                key={c.id}
                type="button"
                className={styles.chip}
                aria-pressed={category === c.id}
                disabled={categoryCounts[c.id] === 0 && category !== c.id}
                onClick={() => setCategory(category === c.id ? "all" : c.id)}
              >
                {c.label} <span>{categoryCounts[c.id]}</span>
              </button>
            ))}
          </div>
        </div>
      )}

      <PageStatus loading={loading && !data} error={error} onRetry={reload} />

      {data && selectable.length > 0 && (
        <div className={styles.bulkBar} data-active={selected.size > 0 || undefined}>
          <label className={styles.selectAll}>
            <input ref={selectAllRef} type="checkbox" checked={allSelected} onChange={(e) => selectAll(e.target.checked)} />
            <span>{selected.size > 0 ? `${selected.size} selected` : "Select all"}</span>
          </label>
          {selected.size > 0 && (
            <div className={styles.bulkActions}>
              <Button size="sm" variant="ghost" onClick={() => bulk("read")}>
                Mark read
              </Button>
              <Button size="sm" variant="ghost" onClick={() => bulk("unread")}>
                Mark unread
              </Button>
              <Button size="sm" variant="ghost" onClick={() => bulk("archive")}>
                Archive
              </Button>
              <Button size="sm" variant="ghost" onClick={() => setSelected(new Set())}>
                Clear
              </Button>
            </div>
          )}
        </div>
      )}

      {data && filtered.length === 0 && (
        hasFilters ? (
          <EmptyState title="No notifications match your filters">
            <Button size="sm" variant="ghost" onClick={clearFilters}>
              Clear filters
            </Button>
          </EmptyState>
        ) : (
          <EmptyState title={tab === "unread" ? "No unread notifications" : tab === "archived" ? "Nothing archived" : "You're all caught up"}>
            New notifications will show up here.
          </EmptyState>
        )
      )}

      {groups.length > 0 && (
        <NotificationList
          groups={groups}
          selected={selected}
          onSelect={select}
          onOpen={open}
          onToggleRead={toggleRead}
          onArchive={archive}
        />
      )}

      {filtered.length > 0 && (
        <div className={styles.footer}>
          <p>
            Showing {shown.length} of {filtered.length}
          </p>
          {shown.length < filtered.length && (
            <Button size="sm" variant="ghost" onClick={() => setVisible((v) => v + PAGE_SIZE)}>
              Show more
            </Button>
          )}
        </div>
      )}
    </>
  );
}
