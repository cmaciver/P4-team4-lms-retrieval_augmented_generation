"use client";

import Link from "next/link";
import { fetchReportSummary } from "@/features/services/notification.service";
import { useApi } from "@/hooks/useApi";
import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { StatCard } from "@/components/molecules/StatCard/StatCard";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./page.module.css";

/* PAGE: /admin — platform metrics for admins (M6 reporting). */
export default function AdminDashboardPage() {
  return (
    <AppLayout roles={["ADMIN"]}>
      <AdminDashboard />
    </AppLayout>
  );
}

function AdminDashboard() {
  const { data: r, loading, error, reload } = useApi(() => fetchReportSummary(), []);
  const roleMax = r ? Math.max(1, ...Object.values(r.usersByRole)) : 1;

  return (
    <>
      <PageHeader
        title="Admin dashboard"
        subtitle="How the platform is doing right now."
        actions={<Button onClick={reload}>Refresh</Button>}
      />
      <PageStatus loading={loading && !r} error={error} onRetry={reload} />
      {r && (
        <>
          {r.pendingModerationCount > 0 && (
            <Alert
              tone="warning"
              action={
                <Button size="sm" variant="primary" href="/admin/reviews">
                  Moderate reviews
                </Button>
              }
            >
              {r.pendingModerationCount} review{r.pendingModerationCount === 1 ? " is" : "s are"} waiting for approval.
            </Alert>
          )}

          <div className={styles.stats}>
            <StatCard label="Users" value={r.totalUsers} />
            <StatCard label="Published courses" value={r.totalPublishedCourses} />
            <StatCard label="Enrollments" value={r.totalEnrollments} hint={`${r.activeEnrollments} active · ${r.completedEnrollments} completed`} />
            <StatCard label="Avg. completion" value={`${r.averageCompletionPercent}%`} hint="across all enrollments" />
            <StatCard label="Avg. rating" value={r.averageCourseRating !== null ? `★ ${r.averageCourseRating.toFixed(1)}` : "—"} hint="approved reviews" />
            <StatCard label="Assessment pass rate" value={`${r.assessmentPassRate}%`} hint={`${r.totalAttempts} attempts`} />
          </div>

          <div className={styles.columns}>
            <section className={styles.card}>
              <h2 className={styles.heading}>Users by role</h2>
              <ul className={styles.bars}>
                {Object.entries(r.usersByRole).map(([role, count]) => (
                  <li key={role} className={styles.bar}>
                    <span className={styles.barLabel}>{role.toLowerCase()}</span>
                    <span className={styles.track} aria-hidden>
                      <span className={styles.fill} style={{ width: `${(count / roleMax) * 100}%` }} />
                    </span>
                    <span className={styles.barValue}>{count}</span>
                  </li>
                ))}
              </ul>
              <Link href="/admin/users" className={styles.link}>
                Manage users →
              </Link>
            </section>

            <section className={styles.card}>
              <h2 className={styles.heading}>Most popular courses</h2>
              <table className={styles.table}>
                <thead>
                  <tr>
                    <th>Course</th>
                    <th className={styles.num}>Learners</th>
                    <th className={styles.num}>Rating</th>
                  </tr>
                </thead>
                <tbody>
                  {r.topCourses.map((c) => (
                    <tr key={c.courseId}>
                      <td>
                        <Link href={`/courses/${c.courseId}/overview`}>{c.title}</Link>
                      </td>
                      <td className={styles.num}>{c.enrollments}</td>
                      <td className={styles.num}>
                        {c.averageRating !== null ? `★ ${c.averageRating.toFixed(1)} (${c.reviewCount})` : "—"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <Link href="/admin/courses" className={styles.link}>
                All courses →
              </Link>
            </section>
          </div>
        </>
      )}
    </>
  );
}
