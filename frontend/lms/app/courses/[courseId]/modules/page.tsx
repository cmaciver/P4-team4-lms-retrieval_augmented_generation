"use client";

import { useParams } from "next/navigation";
import { fetchCourse } from "@/features/services/content.service";
import { fetchCourseDetail } from "@/features/services/course.service";
import { useApi } from "@/hooks/useApi";
import { useAuth } from "@/hooks/useAuth";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { ContentModuleList } from "@/components/organisms/ContentModuleList/ContentModuleList";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";

/*
 * PAGE: /courses/[courseId]/modules  (M3 — View Course/Study)
 * -----------------------------------------------------------
 * The file path IS the URL. [courseId] is a variable: visiting
 * /courses/1/modules gives courseId = "1" (read with useParams).
 *
 * The page's job (Atomic Design): get the data, then hand it to the
 * template and organisms. It has no styling of its own.
 * Only enrolled learners, the course's trainer and admins can see the lessons
 * (fetchCourse throws a 403 otherwise, P2-CONT-003).
 */
export default function CourseModulesPage() {
  const { courseId } = useParams<{ courseId: string }>();
  const { hasRole } = useAuth();
  const detail = useApi(() => fetchCourseDetail(courseId), [courseId]);
  const course = useApi(() => fetchCourse(courseId), [courseId]);
  const title = detail.data?.title ?? course.data?.title ?? "Course";

  return (
    <ContentLayout
      sidebar={<ContentSidebar courseId={courseId} courseTitle={title} active="modules" canEdit={detail.data?.viewer.canEdit} />}
    >
      <Breadcrumb
        items={[
          hasRole("LEARNER") ? { label: "My Learning", href: "/learner" } : { label: "Catalogue", href: "/courses" },
          { label: title, href: `/courses/${courseId}/overview` },
          { label: "Modules" },
        ]}
      />
      {course.error ? (
        <Alert
          tone="warning"
          action={
            <Button size="sm" variant="primary" href={`/courses/${courseId}/overview`}>
              Go to course overview
            </Button>
          }
        >
          {course.error}
        </Alert>
      ) : (
        <PageStatus loading={course.loading && !course.data} />
      )}
      {course.data && <ContentModuleList course={course.data} />}
    </ContentLayout>
  );
}
