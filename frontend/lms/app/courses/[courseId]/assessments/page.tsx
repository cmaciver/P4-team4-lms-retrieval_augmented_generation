"use client";

import { useParams } from "next/navigation";
import { fetchCourseDetail } from "@/features/services/course.service";
import { fetchCourseAssessments } from "@/features/services/assessment.service";
import { useApi } from "@/hooks/useApi";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { AssessmentCard } from "@/components/organisms/AssessmentCard/AssessmentCard";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { EmptyState } from "@/components/molecules/EmptyState/EmptyState";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";

/* PAGE: /courses/[courseId]/assessments — the course's quizzes, scores and attempts (M4). */
export default function CourseAssessmentsPage() {
  const { courseId } = useParams<{ courseId: string }>();
  const detail = useApi(() => fetchCourseDetail(courseId), [courseId]);
  const list = useApi(() => fetchCourseAssessments(courseId), [courseId]);
  const v = detail.data?.viewer;
  const canEdit = !!v?.canEdit;
  const canTake = !!v?.enrollmentId;

  return (
    <ContentLayout
      sidebar={<ContentSidebar courseId={courseId} courseTitle={detail.data?.title ?? "Course"} active="assessments" canEdit={canEdit} />}
    >
      <Breadcrumb items={[{ label: detail.data?.title ?? "Course", href: `/courses/${courseId}/overview` }, { label: "Assessments" }]} />
      <PageHeader
        title="Assessments"
        subtitle="Pass every assessment and finish the required lessons to complete the course."
        actions={canEdit && <Button variant="primary" href={`/courses/${courseId}/assessments/new`}>New assessment</Button>}
      />

      {list.error ? (
        <Alert tone="warning" action={<Button size="sm" variant="primary" href={`/courses/${courseId}/overview`}>Go to course overview</Button>}>
          {list.error}
        </Alert>
      ) : (
        <PageStatus loading={list.loading && !list.data} />
      )}

      {list.data?.length === 0 && (
        <EmptyState title="No assessments yet">
          {canEdit ? "Create one so learners can check what they've learned." : "This course has no quizzes."}
        </EmptyState>
      )}
      {list.data?.map((a) => (
        <AssessmentCard key={a.assessmentId} assessment={a} canTake={canTake} canEdit={canEdit} />
      ))}
    </ContentLayout>
  );
}
