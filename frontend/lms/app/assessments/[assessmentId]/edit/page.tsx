"use client";

import { useParams, useRouter } from "next/navigation";
import { fetchAssessment, saveAssessment } from "@/features/services/assessment.service";
import { fetchCourseOverview, fetchRawContent } from "@/features/services/content.service";
import { useApi } from "@/hooks/useApi";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { AssessmentBuilder } from "@/components/organisms/AssessmentBuilder/AssessmentBuilder";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Alert } from "@/components/molecules/Alert/Alert";

/* PAGE: /assessments/[assessmentId]/edit — the trainer changes a quiz (until someone has taken it) (M4). */
export default function EditAssessmentPage() {
  const { assessmentId } = useParams<{ assessmentId: string }>();
  const router = useRouter();
  const assessment = useApi(() => fetchAssessment(assessmentId), [assessmentId]);
  const courseId = assessment.data?.courseId;
  const detail = useApi(() => (courseId ? fetchCourseOverview(courseId) : Promise.resolve(null)), [courseId]);
  const outline = useApi(() => (courseId ? fetchRawContent(courseId) : Promise.resolve(null)), [courseId]);
  const a = assessment.data;
  const course = detail.data;

  return (
    <ContentLayout sidebar={<ContentSidebar courseId={String(courseId ?? "")} courseTitle={a?.courseTitle ?? "Course"} active="assessments" canEdit />}>
      <Breadcrumb
        items={[
          { label: a?.courseTitle ?? "Course", href: courseId ? `/courses/${courseId}/edit?tab=assessments` : undefined },
          { label: a?.title ?? "Assessment", href: `/assessments/${assessmentId}` },
          { label: "Edit" },
        ]}
      />
      <PageHeader title="Edit assessment" />
      <PageStatus loading={(assessment.loading && !a) || (!!courseId && detail.loading && !course)} error={assessment.error ?? detail.error} />
      {course && !course.viewer.canEdit && <Alert tone="error">Only the course&apos;s trainer or an admin can edit this.</Alert>}
      {a && course?.viewer.canEdit && (
        <AssessmentBuilder
          modules={course.modules}
          lessons={outline.data?.modules.flatMap((m) => m.lessons.map((l) => ({ lessonId: l.id, title: l.title }))) ?? []}
          existing={a}
          onCancel={() => router.push(`/assessments/${assessmentId}`)}
          onSave={async (req) => {
            await saveAssessment(a.courseId, req);
            router.push(`/assessments/${assessmentId}`);
          }}
        />
      )}
    </ContentLayout>
  );
}
