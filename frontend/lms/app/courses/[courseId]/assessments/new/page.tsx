"use client";

import { useParams, useRouter } from "next/navigation";
import { fetchCourseOverview } from "@/features/services/content.service";
import { saveAssessment } from "@/features/services/assessment.service";
import { useApi } from "@/hooks/useApi";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { AssessmentBuilder } from "@/components/organisms/AssessmentBuilder/AssessmentBuilder";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Alert } from "@/components/molecules/Alert/Alert";

/* PAGE: /courses/[courseId]/assessments/new — the trainer builds a new quiz (M4). */
export default function NewAssessmentPage() {
  const { courseId } = useParams<{ courseId: string }>();
  const router = useRouter();
  const detail = useApi(() => fetchCourseOverview(courseId), [courseId]);
  const course = detail.data;

  return (
    <ContentLayout sidebar={<ContentSidebar courseId={courseId} courseTitle={course?.title ?? "Course"} active="assessments" canEdit />}>
      <Breadcrumb items={[{ label: course?.title ?? "Course", href: `/courses/${courseId}/edit?tab=assessments` }, { label: "New assessment" }]} />
      <PageHeader title="New assessment" subtitle="Multiple choice, one correct answer per question. Scores are percentages." />
      <PageStatus loading={detail.loading && !course} error={detail.error} onRetry={detail.reload} />
      {course && course.modules.length === 0 && <Alert tone="warning">Add a module with lessons before creating an assessment.</Alert>}
      {course && course.modules.length > 0 && (
        <AssessmentBuilder
          modules={course.modules}
          onCancel={() => router.push(`/courses/${courseId}/edit?tab=assessments`)}
          onSave={async (req) => {
            const saved = await saveAssessment(courseId, req);
            router.push(`/assessments/${saved.assessmentId}`);
          }}
        />
      )}
    </ContentLayout>
  );
}
