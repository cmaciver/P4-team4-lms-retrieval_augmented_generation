"use client";

import { useParams } from "next/navigation";
import { fetchCourse } from "@/features/services/content.service";
import { fetchCourseDetail } from "@/features/services/course.service";
import { findLessonContext } from "@/features/utils/content.lessons";
import { useApi } from "@/hooks/useApi";
import { useAuth } from "@/hooks/useAuth";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import { ContentLessonHeader } from "@/components/organisms/ContentLessonHeader/ContentLessonHeader";
import { ContentLessonViewer } from "@/components/organisms/ContentLessonViewer/ContentLessonViewer";
import { ContentLessonFooter } from "@/components/organisms/ContentLessonFooter/ContentLessonFooter";

/*
 * PAGE: /courses/[courseId]/lessons/[lessonId]  (M3 — View Lesson)
 * ----------------------------------------------------------------
 * TWO fill-in-the-blank folders this time:
 *   /courses/1/lessons/5  ->  courseId = "1", lessonId = "5"
 *
 *   1. read the ids from the URL
 *   2. get the course data
 *   3. find this lesson (+ its module and neighbors) in that data
 *   4. hand the pieces to the template and organisms
 */
export default function LessonPage() {
  const { courseId, lessonId } = useParams<{ courseId: string; lessonId: string }>();
  const { hasRole } = useAuth();
  const detail = useApi(() => fetchCourseDetail(courseId), [courseId]);
  const course = useApi(() => fetchCourse(courseId), [courseId]);
  const context = course.data ? findLessonContext(course.data, lessonId) : null;
  const title = detail.data?.title ?? course.data?.title ?? "Course";
  // Only an enrolled learner tracks progress (trainers/admins preview without it)
  const canTrackProgress = !!detail.data?.viewer.enrollmentId;

  return (
    <ContentLayout
      sidebar={<ContentSidebar courseId={courseId} courseTitle={title} active="modules" canEdit={detail.data?.viewer.canEdit} />}
    >
      <Breadcrumb
        items={[
          hasRole("LEARNER") ? { label: "My Learning", href: "/learner" } : { label: "Catalogue", href: "/courses" },
          { label: title, href: `/courses/${courseId}/modules` },
          ...(context ? [{ label: `Module ${context.module.number}`, href: `/courses/${courseId}/modules` }] : []),
          { label: context?.lesson.title ?? "Lesson" },
        ]}
      />

      {course.error && (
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
      )}
      <PageStatus loading={course.loading && !course.data} />
      {course.data && !context && <Alert tone="error">That lesson isn&apos;t part of this course.</Alert>}

      {context && (
        <>
          <ContentLessonHeader lesson={context.lesson} module={context.module} />
          <ContentLessonViewer lesson={context.lesson} courseId={courseId} />
          {/* key: start fresh when you move to another lesson */}
          <ContentLessonFooter
            key={context.lesson.id}
            courseId={courseId}
            lesson={context.lesson}
            prev={context.prev}
            next={context.next}
            canTrackProgress={canTrackProgress}
          />
        </>
      )}
    </ContentLayout>
  );
}
