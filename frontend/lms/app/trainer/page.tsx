"use client";

import { fetchMyCourses } from "@/features/services/course.service";
import { useApi } from "@/hooks/useApi";
import { useAuth } from "@/hooks/useAuth";
import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { CourseTable } from "@/components/organisms/CourseTable/CourseTable";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { StatCard } from "@/components/molecules/StatCard/StatCard";
import { EmptyState } from "@/components/molecules/EmptyState/EmptyState";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./page.module.css";

/* PAGE: /trainer — the trainer's dashboard: their courses, status and learners (M2). */
export default function TrainerHomePage() {
  return (
    <AppLayout roles={["TRAINER"]}>
      <TrainerHome />
    </AppLayout>
  );
}

function TrainerHome() {
  const { user } = useAuth();
  const { data, loading, error, reload } = useApi(() => fetchMyCourses(), []);
  const courses = data?.content ?? [];
  const published = courses.filter((c) => c.status === "PUBLISHED").length;
  const learners = courses.reduce((sum, c) => sum + c.enrollmentCount, 0);
  const rated = courses.filter((c) => c.averageRating !== null);
  const avgRating = rated.length ? rated.reduce((s, c) => s + (c.averageRating ?? 0), 0) / rated.length : null;

  return (
    <>
      <PageHeader
        title={`Hi ${user?.fullName.split(" ")[0] ?? ""}, here are your courses`}
        subtitle="Create courses, add lessons and quizzes, then publish them to the catalogue."
        actions={
          <Button variant="primary" href="/courses/create">
            New course
          </Button>
        }
      />
      <PageStatus loading={loading && !data} error={error} onRetry={reload} />
      {data && (
        <>
          <div className={styles.stats}>
            <StatCard label="Courses" value={courses.length} hint={`${published} published`} />
            <StatCard label="Learners" value={learners} hint="across all your courses" />
            <StatCard label="Average rating" value={avgRating ? `★ ${avgRating.toFixed(1)}` : "—"} hint="approved reviews" />
          </div>
          {courses.length === 0 ? (
            <EmptyState title="No courses yet" action={<Button variant="primary" href="/courses/create">Create your first course</Button>}>
              Start with a title and description. You can add modules and lessons next.
            </EmptyState>
          ) : (
            <CourseTable
              courses={courses}
              actions={(c) => (
                <>
                  <Button size="sm" href={`/courses/${c.courseId}/overview`}>
                    View
                  </Button>
                  <Button size="sm" variant="primary" href={`/courses/${c.courseId}/edit`}>
                    Manage
                  </Button>
                </>
              )}
            />
          )}
        </>
      )}
    </>
  );
}
