"use client";

import { useRequireAuth } from "@/hooks/useRequireAuth";
import { AppTopNav } from "@/components/organisms/AppTopNav/AppTopNav";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import styles from "./ContentLayout.module.css";

/*
 * TEMPLATE: ContentLayout — the skeleton of any page inside a course:
 *
 *   ┌──────────────── topNav ────────────────┐
 *   │ sidebar │          children            │
 *   └─────────┴──────────────────────────────┘
 *
 * It has no idea what goes in the slots; the page passes them in.
 * That's the point of a template: same layout, different content.
 * Every course page needs a logged-in user, so the template checks that too.
 */
type ContentLayoutProps = {
  topNav?: React.ReactNode;
  sidebar: React.ReactNode;
  children: React.ReactNode;
};

export function ContentLayout({ topNav, sidebar, children }: ContentLayoutProps) {
  const { allowed } = useRequireAuth();
  return (
    <div className={styles.layout}>
      {topNav ?? <AppTopNav />}
      {allowed ? (
        <div className={styles.body}>
          <aside className={styles.aside}>{sidebar}</aside>
          <main className={styles.main}>{children}</main>
        </div>
      ) : (
        <PageStatus loading />
      )}
    </div>
  );
}
