"use client";

import { useState } from "react";
import Link from "next/link";
import type { ReviewDetail } from "@/features/types/api.types";
import { Stars } from "@/components/atoms/Stars/Stars";
import { Badge } from "@/components/atoms/Badge/Badge";
import { Button } from "@/components/atoms/Button/Button";
import { formatDate } from "@/features/utils/format";
import styles from "./ReviewModerationList.module.css";

/* ORGANISM: ReviewModerationList (M5) — the admin's queue: approve or reject each review. */
type Props = {
  reviews: ReviewDetail[];
  busyId?: number | null;
  onDecide: (review: ReviewDetail, decision: "APPROVED" | "REJECTED", reason?: string) => void;
};

export function ReviewModerationList({ reviews, busyId, onDecide }: Props) {
  const [reasons, setReasons] = useState<Record<number, string>>({});
  return (
    <ul className={styles.list}>
      {reviews.map((r) => (
        <li key={r.reviewId} className={styles.item}>
          <div className={styles.top}>
            <div>
              <Link href={`/courses/${r.courseId}/reviews`} className={styles.course}>
                {r.courseTitle}
              </Link>
              <p className={styles.meta}>
                {r.reviewerName} · {formatDate(r.createdAt)}
              </p>
            </div>
            <Badge tone={r.moderationStatus === "APPROVED" ? "success" : r.moderationStatus === "PENDING" ? "warning" : "danger"}>
              {r.moderationStatus.toLowerCase()}
            </Badge>
          </div>
          <Stars value={r.rating} />
          <p className={styles.comment}>{r.comment ?? <em>No comment.</em>}</p>
          <div className={styles.actions}>
            <input
              type="text"
              className={styles.reason}
              placeholder="Reason (optional, sent to the learner)"
              aria-label={`Reason for ${r.reviewerName}'s review`}
              value={reasons[r.reviewId] ?? ""}
              onChange={(e) => setReasons((x) => ({ ...x, [r.reviewId]: e.target.value }))}
            />
            {r.moderationStatus !== "APPROVED" && (
              <Button size="sm" variant="success" disabled={busyId === r.reviewId} onClick={() => window.confirm(`Approve ${r.reviewerName}'s review?`) && onDecide(r, "APPROVED", reasons[r.reviewId])}>
                Approve
              </Button>
            )}
            {r.moderationStatus !== "REJECTED" && (
              <Button size="sm" variant="danger" disabled={busyId === r.reviewId} onClick={() => window.confirm(`Reject ${r.reviewerName}'s review?`) && onDecide(r, "REJECTED", reasons[r.reviewId])}>
                Reject
              </Button>
            )}
          </div>
        </li>
      ))}
    </ul>
  );
}
