"use client";

import { useState } from "react";
import { useParams } from "next/navigation";
import { fetchCourseDetail } from "@/features/services/course.service";
import { deleteReview, fetchCourseReviews, fetchRatingSummary } from "@/features/services/review.service";
import { errorMessage } from "@/features/services/api.client";
import { useApi } from "@/hooks/useApi";
import { ContentLayout } from "@/components/templates/ContentLayout/ContentLayout";
import { ContentSidebar } from "@/components/organisms/ContentSidebar/ContentSidebar";
import { ReviewSummary } from "@/components/organisms/ReviewSummary/ReviewSummary";
import { ReviewList } from "@/components/organisms/ReviewList/ReviewList";
import { ReviewForm } from "@/components/organisms/ReviewForm/ReviewForm";
import { Breadcrumb } from "@/components/molecules/Breadcrumb/Breadcrumb";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { EmptyState } from "@/components/molecules/EmptyState/EmptyState";
import { Alert } from "@/components/molecules/Alert/Alert";
import { Button } from "@/components/atoms/Button/Button";
import styles from "./page.module.css";

/* PAGE: /courses/[courseId]/reviews — ratings, reviews, and your own review (M5). */
export default function CourseReviewsPage() {
  const { courseId } = useParams<{ courseId: string }>();
  const detail = useApi(() => fetchCourseDetail(courseId), [courseId]);
  const summary = useApi(() => fetchRatingSummary(courseId), [courseId]);
  const reviews = useApi(() => fetchCourseReviews(courseId), [courseId]);
  const [editing, setEditing] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  const v = detail.data?.viewer;
  const list = reviews.data?.content ?? [];
  const mine = list.find((r) => r.mine);
  const canReview = v?.enrollmentStatus === "COMPLETED" && v.enrollmentId !== null;

  function refresh(text: string) {
    setEditing(false);
    setMessage(text);
    reviews.reload();
    summary.reload();
    detail.reload();
  }

  async function handleDelete() {
    if (!mine || !window.confirm("Delete your review?")) return;
    try {
      await deleteReview(mine.reviewId);
      refresh("Your review was deleted.");
    } catch (err) {
      setMessage(errorMessage(err));
    }
  }

  return (
    <ContentLayout
      sidebar={<ContentSidebar courseId={courseId} courseTitle={detail.data?.title ?? "Course"} active="reviews" canEdit={v?.canEdit} />}
    >
      <Breadcrumb items={[{ label: detail.data?.title ?? "Course", href: `/courses/${courseId}/overview` }, { label: "Reviews" }]} />
      <PageHeader title="Reviews" subtitle="What learners who finished this course thought." />

      {message && <Alert tone="success">{message}</Alert>}
      {summary.data && <ReviewSummary summary={summary.data} />}

      {canReview && v?.enrollmentId && !mine && (
        <ReviewForm enrollmentId={v.enrollmentId} onSaved={() => refresh("Thanks! Your review was sent for approval.")} />
      )}
      {canReview && v?.enrollmentId && mine && editing && (
        <ReviewForm
          enrollmentId={v.enrollmentId}
          existing={{ reviewId: mine.reviewId, rating: mine.rating, comment: mine.comment }}
          onSaved={() => refresh("Your review was updated and sent for approval again.")}
          onCancel={() => setEditing(false)}
        />
      )}
      {mine && !editing && (
        <Alert
          tone={mine.moderationStatus === "APPROVED" ? "success" : mine.moderationStatus === "PENDING" ? "info" : "warning"}
          action={
            <span className={styles.actions}>
              {mine.moderationStatus !== "REJECTED" && (
                <Button size="sm" onClick={() => setEditing(true)}>
                  Edit
                </Button>
              )}
              <Button size="sm" variant="danger" onClick={handleDelete}>
                Delete
              </Button>
            </span>
          }
        >
          {mine.moderationStatus === "PENDING" && "Your review is waiting for an admin to approve it."}
          {mine.moderationStatus === "APPROVED" && "Your review is public."}
          {mine.moderationStatus === "REJECTED" && "Your review wasn't approved. You can delete it and write a new one."}
        </Alert>
      )}
      {v?.enrollmentId && !canReview && (
        <Alert tone="info">Finish the course to leave a review.</Alert>
      )}

      <PageStatus loading={reviews.loading && !reviews.data} error={reviews.error} onRetry={reviews.reload} />
      {reviews.data && list.length === 0 && <EmptyState title="No reviews yet">Be the first to finish the course and review it.</EmptyState>}
      {list.length > 0 && <ReviewList reviews={list} />}
    </ContentLayout>
  );
}
