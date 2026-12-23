"use client";

import { useState } from "react";
import { fetchModerationQueue, moderateReview } from "@/features/services/review.service";
import { errorMessage } from "@/features/services/api.client";
import type { ModerationStatus, ReviewDetail } from "@/features/types/api.types";
import { useApi } from "@/hooks/useApi";
import { AppLayout } from "@/components/templates/AppLayout/AppLayout";
import { ReviewModerationList } from "@/components/organisms/ReviewModerationList/ReviewModerationList";
import { PageHeader } from "@/components/molecules/PageHeader/PageHeader";
import { PageStatus } from "@/components/molecules/PageStatus/PageStatus";
import { EmptyState } from "@/components/molecules/EmptyState/EmptyState";
import { Alert } from "@/components/molecules/Alert/Alert";
import styles from "./page.module.css";

/* PAGE: /admin/reviews — approve or reject learners' reviews before they go public (M5). */
type Tab = ModerationStatus | "ALL";

export default function AdminReviewsPage() {
  return (
    <AppLayout roles={["ADMIN"]}>
      <AdminReviews />
    </AppLayout>
  );
}

function AdminReviews() {
  const [tab, setTab] = useState<Tab>("PENDING");
  const [busyId, setBusyId] = useState<number | null>(null);
  const [message, setMessage] = useState<{ tone: "success" | "error"; text: string } | null>(null);
  const queue = useApi(() => fetchModerationQueue(tab === "ALL" ? undefined : tab), [tab]);

  async function decide(review: ReviewDetail, decision: "APPROVED" | "REJECTED", reason?: string) {
    setBusyId(review.reviewId);
    setMessage(null);
    try {
      await moderateReview(review.reviewId, decision, reason);
      setMessage({
        tone: "success",
        text: `${review.reviewerName}'s review was ${decision === "APPROVED" ? "approved and is now public" : "rejected"}. They've been notified.`,
      });
      queue.reload();
    } catch (err) {
      setMessage({ tone: "error", text: errorMessage(err) });
    } finally {
      setBusyId(null);
    }
  }

  const tabs: { id: Tab; label: string }[] = [
    { id: "PENDING", label: "Pending" },
    { id: "APPROVED", label: "Approved" },
    { id: "REJECTED", label: "Rejected" },
    { id: "ALL", label: "All" },
  ];

  return (
    <>
      <PageHeader title="Review moderation" subtitle="Reviews only appear on a course after you approve them." />
      {message && <Alert tone={message.tone}>{message.text}</Alert>}
      <div className={styles.tabs} role="tablist">
        {tabs.map((t) => (
          <button key={t.id} type="button" role="tab" aria-selected={tab === t.id} className={styles.tab} onClick={() => setTab(t.id)}>
            {t.label}
          </button>
        ))}
      </div>
      <PageStatus loading={queue.loading && !queue.data} error={queue.error} onRetry={queue.reload} />
      {queue.data?.content.length === 0 && (
        <EmptyState title={tab === "PENDING" ? "Nothing to moderate" : "No reviews here"}>
          {tab === "PENDING" ? "New reviews show up here when learners submit them." : "Try another tab."}
        </EmptyState>
      )}
      {queue.data && queue.data.content.length > 0 && (
        <ReviewModerationList reviews={queue.data.content} busyId={busyId} onDecide={decide} />
      )}
    </>
  );
}
