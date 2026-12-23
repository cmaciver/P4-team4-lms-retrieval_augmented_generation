"use client";

import { useRequireAuth } from "@/hooks/useRequireAuth";
import { AppTopNav } from "@/components/organisms/AppTopNav/AppTopNav";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import type { Role } from "@/features/types/api.types";
import styles from "./AppLayout.module.css";

/*
 * TEMPLATE: AppLayout — top bar + a centered content column.
 * `roles` limits who may open the page (e.g. ["ADMIN"]); leave it out for any logged-in user.
 */
type AppLayoutProps = {
  roles?: Role[];
  children: React.ReactNode;
};

export function AppLayout({ roles, children }: AppLayoutProps) {
  const { allowed } = useRequireAuth(roles);
  return (
    <div className={styles.layout}>
      <AppTopNav />
      <main className={styles.main}>{allowed ? children : <PageStatus loading />}</main>
    </div>
  );
}
