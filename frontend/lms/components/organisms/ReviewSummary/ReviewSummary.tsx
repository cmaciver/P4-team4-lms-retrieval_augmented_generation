import type { RatingSummary } from "@/features/types/api.types";
import { Stars } from "@/components/atoms/Stars/Stars";
import styles from "./ReviewSummary.module.css";

/* ORGANISM: ReviewSummary (M5) — average rating and a bar for each star level. */
export function ReviewSummary({ summary }: { summary: RatingSummary }) {
  const max = Math.max(1, ...Object.values(summary.distribution));
  return (
    <section className={styles.card}>
      <div className={styles.average}>
        <p className={styles.big}>{summary.averageRating?.toFixed(1) ?? "–"}</p>
        <Stars value={summary.averageRating ?? 0} size={20} />
        <p className={styles.count}>
          {summary.totalReviews} review{summary.totalReviews === 1 ? "" : "s"}
        </p>
      </div>
      <ul className={styles.bars}>
        {[5, 4, 3, 2, 1].map((stars) => {
          const count = summary.distribution[String(stars)] ?? 0;
          return (
            <li key={stars} className={styles.bar}>
              <span className={styles.barLabel}>{stars} ★</span>
              <span className={styles.track} aria-hidden>
                <span className={styles.fill} style={{ width: `${(count / max) * 100}%` }} />
              </span>
              <span className={styles.barCount}>{count}</span>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
