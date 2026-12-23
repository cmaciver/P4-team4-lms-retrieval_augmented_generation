"use client";

import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { StatCard } from "@/components/molecules/StatCard/StatCard";
import { EmptyState } from "@/components/molecules/EmptyState/EmptyState";
import { Button } from "@/components/atoms/Button/Button";
import { EnrollmentCard } from "@/components/organisms/EnrollmentCard/EnrollmentCard";
import { fetchMyEnrollments } from "@/features/services/enrollment.service";
import { useApi } from "@/hooks/useApi";
import { useAuth } from "@/hooks/useAuth";
import styles from "./page.module.css";

/* PAGE: /learner — "My Learning": the learner's enrolled courses and progress. */
export default function LearnerHomePage() {
  return (
    <AppLayout roles={["LEARNER"]}>
      <LearnerHome />
    </AppLayout>
  );
}

function LearnerHome() {
  const { user } = useAuth();
  const { data, loading, error, reload } = useApi(() => fetchMyEnrollments(), []);
  const enrollments = (data?.content ?? []).filter((e) => e.status !== "REJECTED");
  const active = enrollments.filter((e) => e.status === "CONFIRMED");
  const completed = enrollments.filter((e) => e.status === "COMPLETED");
  const avg = enrollments.length
    ? Math.round(enrollments.reduce((sum, e) => sum + e.progressPercent, 0) / enrollments.length)
    : 0;

  return (
    <>
      <PageHeader
        title={`Welcome back, ${user?.fullName.split(" ")[0] ?? ""}`}
        subtitle="Your courses and where you left off."
        actions={
          <Button variant="primary" href="/courses">
            Browse courses
          </Button>
        }
      />

      <PageStatus loading={loading && !data} error={error} onRetry={reload} />

      {data && (
        <>
          <div className={styles.stats}>
            <StatCard label="In progress" value={active.length} />
            <StatCard label="Completed" value={completed.length} />
            <StatCard label="Average progress" value={`${avg}%`} />
          </div>

          {enrollments.length === 0 ? (
            <EmptyState
              title="You haven't enrolled in a course yet"
              action={
                <Button variant="primary" href="/courses">
                  Find a course
                </Button>
              }
            >
              Browse the catalogue and enroll to get started.
            </EmptyState>
          ) : (
            <>
              {active.length > 0 && (
                <section className={styles.section}>
                  <h2 className={styles.heading}>In progress</h2>
                  <div className={styles.list}>
                    {active.map((e) => (
                      <EnrollmentCard key={e.enrollmentId} enrollment={e} />
                    ))}
                  </div>
                </section>
              )}
              {completed.length > 0 && (
                <section className={styles.section}>
                  <h2 className={styles.heading}>Completed</h2>
                  <div className={styles.list}>
                    {completed.map((e) => (
                      <EnrollmentCard key={e.enrollmentId} enrollment={e} />
                    ))}
                  </div>
                </section>
              )}
            </>
          )}
        </>
      )}
    </>
  );
}
