"use client";

import { useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { CourseHeader } from "@/components/organisms/CourseHeader/CourseHeader";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import { ProgressBar } from "@/components/atoms/ProgressBar/ProgressBar";
import { fetchCourseOverview } from "@/features/services/content.service";
import { enroll, waitForEnrollment } from "@/features/services/enrollment.service";
import { errorMessage } from "@/features/services/api.client";
import { useApi } from "@/hooks/useApi";
import { useAuth } from "@/hooks/useAuth";
import styles from "./page.module.css";

/* PAGE: /courses/[courseId]/overview — what the course is about, and the Enroll button (M2 + M4). */
export default function CourseOverviewPage() {
  const { courseId } = useParams<{ courseId: string }>();
  const { hasRole } = useAuth();
  const { data: course, loading, error, reload } = useApi(() => fetchCourseOverview(courseId), [courseId]);
  const [busy, setBusy] = useState(false);
  const [pending, setPending] = useState(false); // enrolled, but not finished when we stopped waiting
  const [message, setMessage] = useState<{ tone: "success" | "error" | "info"; text: string } | null>(null);

  async function handleEnroll() {
    setBusy(true);
    setMessage(null);
    try {
      const { enrollmentId } = await enroll(courseId);
      const result = await waitForEnrollment(courseId, enrollmentId);
      if (result === "ready") {
        setMessage({ tone: "success", text: "You're enrolled! Your first lesson is ready." });
      } else if (result === "rejected") {
        setMessage({ tone: "error", text: "Your enrollment couldn't be completed. This course may no longer be open." });
      } else {
        setPending(true);
        setMessage({ tone: "info", text: "Your enrollment is taking longer than usual. Refresh this page in a minute." });
      }
      reload();
    } catch (err) {
      setMessage({ tone: "error", text: errorMessage(err) });
    } finally {
      setBusy(false);
    }
  }

  const v = course?.viewer;
  const enrolled = !!v?.enrollmentId;

  return (
    <ContentLayout
      sidebar={<ContentSidebar courseId={courseId} courseTitle={course?.title ?? "Course"} active="overview" canEdit={v?.canEdit} />}
    >
      <Breadcrumb
        items={[
          hasRole("LEARNER") ? { label: "My Learning", href: "/learner" } : { label: "Catalogue", href: "/courses" },
          { label: course?.title ?? "Course" },
        ]}
      />
      <PageStatus loading={loading && !course} error={error} onRetry={reload} />

      {course && v && (
        <>
          {message && <Alert tone={message.tone}>{message.text}</Alert>}

          <CourseHeader
            course={course}
            actions={
              <>
                {v.canEnroll && (
                  <Button variant="primary" onClick={handleEnroll} disabled={busy || pending}>
                    {busy || pending ? "Enrolling…" : "Enroll in this course"}
                  </Button>
                )}
                {enrolled && (
                  <>
                    <Button variant="primary" href={`/courses/${courseId}/modules`}>
                      {v.enrollmentStatus === "COMPLETED" ? "Revisit lessons" : v.progressPercent ? "Continue learning" : "Start learning"}
                    </Button>
                    <div className={styles.progress}>
                      <ProgressBar value={v.progressPercent ?? 0} />
                      <span>{v.progressPercent ?? 0}% complete</span>
                    </div>
                  </>
                )}
                {v.canEdit && (
                  <Button href={`/courses/${courseId}/edit`}>Manage course</Button>
                )}
                {!v.canEnroll && !enrolled && !v.canEdit && hasRole("LEARNER") && course.status !== "PUBLISHED" && (
                  <span className={styles.note}>This course isn&apos;t open for enrollment.</span>
                )}
              </>
            }
          />

          {v.enrollmentStatus === "COMPLETED" && !v.reviewId && (
            <Alert
              tone="success"
              action={
                <Button size="sm" variant="success" href={`/courses/${courseId}/reviews`}>
                  Leave a review
                </Button>
              }
            >
              You completed this course. Tell others what you thought!
            </Alert>
          )}

          <section className={styles.card}>
            <h2 className={styles.heading}>About this course</h2>
            <p className={styles.description}>{course.description}</p>
          </section>

          <section className={styles.card}>
            <h2 className={styles.heading}>What&apos;s inside</h2>
            <ol className={styles.outline}>
              {course.modules.map((m) => (
                <li key={m.moduleId} className={styles.module}>
                  <span className={styles.moduleNumber}>{m.sequenceNo}</span>
                  <span className={styles.moduleTitle}>{m.title}</span>
                  <span className={styles.moduleMeta}>
                    {m.lessonCount} lesson{m.lessonCount === 1 ? "" : "s"}
                    {m.assessmentCount > 0 && ` · ${m.assessmentCount} quiz`}
                  </span>
                </li>
              ))}
            </ol>
            {!enrolled && !v.canEdit && (
              <p className={styles.note}>Enroll to open the lessons. <Link href={`/courses/${courseId}/reviews`}>Read the reviews</Link> first.</p>
            )}
          </section>
        </>
      )}
    </ContentLayout>
  );
}
