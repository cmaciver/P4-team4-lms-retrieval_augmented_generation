import type { ReviewPublic } from "@/features/types/api.types";
import { Stars } from "@/components/atoms/Stars/Stars";
import { Badge } from "@/components/atoms/Badge/Badge";
import { formatDate } from "@/features/utils/format";
import styles from "./ReviewList.module.css";

/* ORGANISM: ReviewList (M5) — approved reviews (plus your own, with its moderation status). */
export function ReviewList({ reviews }: { reviews: ReviewPublic[] }) {
  return (
    <ul className={styles.list}>
      {reviews.map((r) => (
        <li key={r.reviewId} className={styles.review} data-mine={r.mine || undefined}>
          <div className={styles.top}>
            <span className={styles.name}>
              {r.reviewerName}
              {r.mine && <span className={styles.you}> (you)</span>}
            </span>
            <span className={styles.date}>{formatDate(r.createdAt)}</span>
          </div>
          <div className={styles.rating}>
            <Stars value={r.rating} />
            {r.moderationStatus === "PENDING" && <Badge tone="warning">Waiting for approval</Badge>}
            {r.moderationStatus === "REJECTED" && <Badge tone="danger">Not approved</Badge>}
          </div>
          {r.comment && <p className={styles.comment}>{r.comment}</p>}
        </li>
      ))}
    </ul>
  );
}
