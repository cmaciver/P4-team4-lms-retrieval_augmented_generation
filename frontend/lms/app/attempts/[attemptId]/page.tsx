"use client";

import { useParams } from "next/navigation";
import { fetchAssessment, fetchAttempt } from "@/features/services/assessment.service";
import { useApi } from "@/hooks/useApi";
import { useAuth } from "@/hooks/useAuth";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { AssessmentAttemptReview } from "@/components/organisms/AssessmentAttemptReview/AssessmentAttemptReview";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { Button } from "@/components/atoms/Button/Button";

/* PAGE: /attempts/[attemptId] — review a submitted attempt question by question (M4). */
export default function AttemptReviewPage() {
  const { attemptId } = useParams<{ attemptId: string }>();
  const { user } = useAuth();
  const { data: attempt, loading, error, reload } = useApi(() => fetchAttempt(attemptId), [attemptId]);
  const mine = attempt && user && attempt.learnerId === user.userId;
  // Only offer "Try again" if the learner still has attempts left
  const retryId = mine && !attempt.passed ? attempt.assessmentId : null;
  const assessment = useApi(() => (retryId ? fetchAssessment(retryId) : Promise.resolve(null)), [retryId]);
  const canRetry = !!assessment.data && assessment.data.attemptsLeft !== 0;

  return (
    <ContentLayout
      sidebar={<ContentSidebar courseId={String(attempt?.courseId ?? "")} courseTitle={attempt?.courseTitle ?? "Course"} active="assessments" />}
    >
      <Breadcrumb
        items={[
          { label: attempt?.courseTitle ?? "Course", href: attempt ? `/courses/${attempt.courseId}/overview` : undefined },
          { label: "Assessments", href: attempt ? `/courses/${attempt.courseId}/assessments` : undefined },
          { label: "Attempt review" },
        ]}
      />
      <PageStatus loading={loading && !attempt} error={error} onRetry={reload} />
      {attempt && (
        <>
          <PageHeader
            title={`Review: ${attempt.assessmentTitle}`}
            subtitle={mine ? "Your answers, with the correct ones highlighted." : `${attempt.learnerName}'s attempt`}
            actions={
              <>
                {canRetry && (
                  <Button variant="primary" href={`/assessments/${attempt.assessmentId}`}>
                    Try again
                  </Button>
                )}
                <Button href={`/courses/${attempt.courseId}/assessments`}>All assessments</Button>
              </>
            }
          />
          <AssessmentAttemptReview attempt={attempt} />
        </>
      )}
    </ContentLayout>
  );
}
