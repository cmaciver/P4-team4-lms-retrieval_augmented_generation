"use client";

import { Suspense, useState } from "react";
import { useParams, useRouter, useSearchParams } from "next/navigation";
import {
  archiveCourse,
  fetchCategories,
  fetchCourseDetail,
  publishCourse,
  updateCourse,
} from "@/features/services/course.service";
import { fetchRawContent, saveCourseContent, toCourse } from "@/features/services/content.service";
import { fetchCourseAssessments } from "@/features/services/assessment.service";
import { fetchCourseLearners } from "@/features/services/enrollment.service";
import { errorMessage } from "@/features/services/api.client";
import { retryWhileNotFound } from "@/features/utils/wait";
import type { CourseDetail } from "@/features/types/api.types";
import { useApi } from "@/hooks/useApi";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { ContentEditor } from "@/components/organisms/ContentEditor/ContentEditor";
import { CourseForm } from "@/components/organisms/CourseForm/CourseForm";
import { AssessmentCard } from "@/components/organisms/AssessmentCard/AssessmentCard";
import { EnrollmentLearnerTable } from "@/components/organisms/EnrollmentLearnerTable/EnrollmentLearnerTable";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { EmptyState } from "@/components/molecules/EmptyState/EmptyState";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import { Badge } from "@/components/atoms/Badge/Badge";
import styles from "./page.module.css";

/*
 * PAGE: /courses/[courseId]/edit — "Manage course" for its trainer (or an admin).
 * Four tabs: course details + publishing (M2), lessons (M3), assessments (M4), learners (M4).
 */
type Tab = "details" | "content" | "assessments" | "learners";

export default function EditCoursePage() {
  return (
    <Suspense fallback={<PageStatus loading />}>
      <EditCourse />
    </Suspense>
  );
}

function EditCourse() {
  const { courseId } = useParams<{ courseId: string }>();
  const router = useRouter();
  const params = useSearchParams();
  const tab = (params.get("tab") as Tab) ?? "details";
  const detail = useApi(() => fetchCourseDetail(courseId), [courseId]);
  const course = detail.data;

  const setTab = (t: Tab) => router.replace(`/courses/${courseId}/edit?tab=${t}`);

  return (
    <ContentLayout sidebar={<ContentSidebar courseId={courseId} courseTitle={course?.title ?? "Course"} active="edit" canEdit />}>
      <Breadcrumb items={[{ label: "My Courses", href: "/trainer" }, { label: course?.title ?? "Course", href: `/courses/${courseId}/overview` }, { label: "Manage" }]} />
      <PageStatus loading={detail.loading && !course} error={detail.error} onRetry={detail.reload} />

      {course && !course.viewer.canEdit && <Alert tone="error">Only this course&apos;s trainer or an admin can manage it.</Alert>}

      {course?.viewer.canEdit && (
        <>
          <PageHeader
            title={course.title}
            subtitle={
              <span className={styles.status}>
                Status:{" "}
                <Badge tone={course.status === "PUBLISHED" ? "success" : course.status === "DRAFT" ? "warning" : "neutral"}>
                  {course.status.toLowerCase()}
                </Badge>
                {course.status === "DRAFT" && " · Learners can't see it until you publish."}
              </span>
            }
            actions={<Button href={`/courses/${courseId}/overview`}>View as learner</Button>}
          />

          <div className={styles.tabs} role="tablist">
            {(["details", "content", "assessments", "learners"] as Tab[]).map((t) => (
              <button key={t} type="button" role="tab" aria-selected={tab === t} className={styles.tab} onClick={() => setTab(t)}>
                {t === "details" ? "Details & publishing" : t === "content" ? "Modules & lessons" : t === "assessments" ? "Assessments" : `Learners (${course.enrollmentCount})`}
              </button>
            ))}
          </div>

          {tab === "details" && <DetailsTab courseId={courseId} onChanged={detail.reload} course={course} />}
          {tab === "content" && <ContentTab courseId={courseId} onSaved={detail.reload} />}
          {tab === "assessments" && <AssessmentsTab courseId={courseId} />}
          {tab === "learners" && <LearnersTab courseId={courseId} />}
        </>
      )}
    </ContentLayout>
  );
}

function DetailsTab({ courseId, course, onChanged }: { courseId: string; course: CourseDetail; onChanged: () => void }) {
  const categories = useApi(() => fetchCategories(), []);
  const [message, setMessage] = useState<{ tone: "success" | "error"; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  async function lifecycle(action: "publish" | "archive") {
    setBusy(true);
    setMessage(null);
    try {
      await (action === "publish" ? publishCourse(courseId) : archiveCourse(courseId));
      setMessage({ tone: "success", text: action === "publish" ? "Published! It's now in the catalogue." : "Archived. It's no longer in the catalogue." });
      onChanged();
    } catch (err) {
      setMessage({ tone: "error", text: errorMessage(err) });
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className={styles.columns}>
      <section className={styles.card}>
        <h2 className={styles.heading}>Course details</h2>
        {course.status === "ARCHIVED" && <Alert tone="info">Archived courses can&apos;t be edited.</Alert>}
        <CourseForm
          key={course.updatedAt}
          initial={{ title: course.title, description: course.description, category: course.category ?? "" }}
          categories={categories.data ?? []}
          submitLabel="Save details"
          disabled={course.status === "ARCHIVED"}
          onSubmit={async (values) => {
            await updateCourse(courseId, values);
            setMessage({ tone: "success", text: "Details saved." });
            onChanged();
          }}
        />
      </section>
      <section className={styles.card}>
        <h2 className={styles.heading}>Publishing</h2>
        {message && <Alert tone={message.tone}>{message.text}</Alert>}
        <p className={styles.muted}>
          {course.status === "PUBLISHED"
            ? "Learners can find and enroll in this course."
            : course.status === "DRAFT"
              ? "Only you and admins can see this course. Publish it when the lessons are ready."
              : "This course is archived: hidden from the catalogue, but enrolled learners keep access."}
        </p>
        <div className={styles.buttons}>
          {course.status === "DRAFT" && (
            <Button variant="success" onClick={() => lifecycle("publish")} disabled={busy}>
              Publish course
            </Button>
          )}
          {course.status === "PUBLISHED" && (
            <Button variant="danger" onClick={() => lifecycle("archive")} disabled={busy}>
              Archive course
            </Button>
          )}
        </div>
      </section>
    </div>
  );
}

function ContentTab({ courseId, onSaved }: { courseId: string; onSaved: () => void }) {
  // A course created a moment ago may not have reached content-service yet
  const [settingUp, setSettingUp] = useState(false);
  const content = useApi(
    async () => toCourse(await retryWhileNotFound(() => fetchRawContent(courseId), () => setSettingUp(true)), []),
    [courseId],
  );
  const [version, setVersion] = useState(0);
  const [notice, setNotice] = useState<{ tone: "success" | "error"; text: string } | null>(null);

  return (
    <>
      {notice && <Alert tone={notice.tone}>{notice.text}</Alert>}
      <PageStatus
        loading={content.loading && !content.data}
        label={settingUp ? "Setting up your course…" : undefined}
        error={content.error}
        onRetry={content.reload}
      />
      {content.data && (
        <ContentEditor
          key={version}
          course={content.data}
          onSave={async (modules) => {
            setNotice(null);
            let failure: string | null = null;
            try {
              await saveCourseContent(courseId, content.data!, modules);
            } catch (err) {
              failure = errorMessage(err);
            }
            // Load what the server now has, THEN restart the editor from it (ids for new items, new order)
            const fresh = await fetchRawContent(courseId).then((c) => toCourse(c, []), () => null);
            if (fresh) content.setData(fresh);
            onSaved();
            setVersion((v) => v + 1);
            setNotice(
              failure
                ? { tone: "error", text: `Some changes weren't saved: ${failure}` }
                : { tone: "success", text: "Changes saved. Learners see the new content straight away." },
            );
          }}
        />
      )}
    </>
  );
}

function AssessmentsTab({ courseId }: { courseId: string }) {
  const list = useApi(() => fetchCourseAssessments(courseId), [courseId]);
  return (
    <>
      <div>
        <Button variant="primary" href={`/courses/${courseId}/assessments/new`}>
          New assessment
        </Button>
      </div>
      <PageStatus loading={list.loading && !list.data} error={list.error} onRetry={list.reload} />
      {list.data?.length === 0 && <EmptyState title="No assessments yet">Add a quiz at the end of a module.</EmptyState>}
      {list.data?.map((a) => (
        <AssessmentCard key={a.assessmentId} assessment={a} canTake={false} canEdit />
      ))}
    </>
  );
}

function LearnersTab({ courseId }: { courseId: string }) {
  const learners = useApi(() => fetchCourseLearners(courseId), [courseId]);
  return (
    <>
      <PageStatus loading={learners.loading && !learners.data} error={learners.error} onRetry={learners.reload} />
      {learners.data?.length === 0 && <EmptyState title="No learners yet">Learners show up here once they enroll.</EmptyState>}
      {learners.data && learners.data.length > 0 && <EnrollmentLearnerTable learners={learners.data} />}
    </>
  );
}
