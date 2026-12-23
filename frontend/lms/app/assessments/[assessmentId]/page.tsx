"use client";

import { useParams } from "next/navigation";
import { fetchAssessment } from "@/features/services/assessment.service";
import { fetchCourseDetail } from "@/features/services/course.service";
import { useApi } from "@/hooks/useApi";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { AssessmentTaker } from "@/components/organisms/AssessmentTaker/AssessmentTaker";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import { Badge } from "@/components/atoms/Badge/Badge";
import styles from "./page.module.css";

/*
 * PAGE: /assessments/[assessmentId] — take a quiz (M4).
 * The course's trainer/admin see a read-only preview with the right answers marked.
 */
export default function TakeAssessmentPage() {
  const { assessmentId } = useParams<{ assessmentId: string }>();
  const assessment = useApi(() => fetchAssessment(assessmentId), [assessmentId]);
  const courseId = assessment.data?.courseId;
  const detail = useApi(() => (courseId ? fetchCourseDetail(courseId) : Promise.resolve(null)), [courseId]);
  const a = assessment.data;
  const v = detail.data?.viewer;
  const preview = !!v?.canEdit;

  return (
    <ContentLayout
      sidebar={
        <ContentSidebar
          courseId={String(courseId ?? "")}
          courseTitle={a?.courseTitle ?? "Course"}
          active="assessments"
          canEdit={preview}
        />
      }
    >
      <Breadcrumb
        items={[
          { label: a?.courseTitle ?? "Course", href: courseId ? `/courses/${courseId}/overview` : undefined },
          { label: "Assessments", href: courseId ? `/courses/${courseId}/assessments` : undefined },
          { label: a?.title ?? "Assessment" },
        ]}
      />
      <PageStatus loading={assessment.loading && !a} error={assessment.error} onRetry={assessment.reload} />

      {a && (
        <>
          <PageHeader
            title={a.title}
            subtitle={
              <>
                {a.moduleTitle} · {a.questions.length} questions · pass mark {a.passScore}%
                {a.description && <span className={styles.description}>{a.description}</span>}
              </>
            }
            actions={preview && <Button href={`/assessments/${a.assessmentId}/edit`}>Edit assessment</Button>}
          />

          {preview ? (
            <>
              <Alert tone="info">
                Preview: this is what learners see. Correct answers are marked for you. {a.status !== "PUBLISHED" && <Badge tone="warning">{a.status.toLowerCase()}</Badge>}
              </Alert>
              <ol className={styles.preview}>
                {a.questions.map((q, i) => (
                  <li key={q.questionId} className={styles.question}>
                    <p className={styles.questionText}>
                      {i + 1}. {q.text}
                    </p>
                    <ul>
                      {q.options.map((o) => (
                        <li key={o.optionId} className={styles.option} data-correct={o.correct || undefined}>
                          {o.text} {o.correct && <Badge tone="success">correct</Badge>}
                        </li>
                      ))}
                    </ul>
                  </li>
                ))}
              </ol>
            </>
          ) : v && !v.enrollmentId ? (
            <Alert tone="warning" action={<Button size="sm" variant="primary" href={`/courses/${a.courseId}/overview`}>Go to course</Button>}>
              Enroll in the course to take this assessment.
            </Alert>
          ) : (
            <AssessmentTaker assessment={a} />
          )}
        </>
      )}
    </ContentLayout>
  );
}
