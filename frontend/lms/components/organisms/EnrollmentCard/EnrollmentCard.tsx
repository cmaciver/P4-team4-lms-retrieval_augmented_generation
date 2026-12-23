import Link from "next/link";
import type { EnrollmentSummary } from "@/features/types/api.types";
import { ProgressBar } from "@/components/atoms/ProgressBar/ProgressBar";
import { Badge } from "@/components/atoms/Badge/Badge";
import { Button } from "@/components/atoms/Button/Button";
import { formatDate } from "@/features/utils/format";
import styles from "./EnrollmentCard.module.css";

/* ORGANISM: EnrollmentCard (M4) — one course on "My Learning": progress and what to do next. */
export function EnrollmentCard({ enrollment: e }: { enrollment: EnrollmentSummary }) {
  const completed = e.status === "COMPLETED";
  return (
    <article className={styles.card}>
      <div className={styles.top}>
        <div>
          <Link href={`/courses/${e.courseId}/overview`} className={styles.title}>
            {e.courseTitle}
          </Link>
          <p className={styles.meta}>
            {[e.category, `by ${e.trainerName}`, `enrolled ${formatDate(e.enrolledAt)}`].filter(Boolean).join(" · ")}
          </p>
        </div>
        {completed ? <Badge tone="success">Completed</Badge> : <Badge tone="info">In progress</Badge>}
      </div>

      <div className={styles.progress}>
        <ProgressBar value={e.progressPercent} />
        <span className={styles.percent}>{e.progressPercent}% of lessons</span>
      </div>

      <div className={styles.actions}>
        <Button variant={completed ? "secondary" : "primary"} size="sm" href={`/courses/${e.courseId}/modules`}>
          {completed ? "Revisit lessons" : e.progressPercent > 0 ? "Continue" : "Start course"}
        </Button>
        <Button size="sm" href={`/courses/${e.courseId}/assessments`}>
          Assessments
        </Button>
        {completed && (
          <Button size="sm" variant={e.reviewId ? "ghost" : "success"} href={`/courses/${e.courseId}/reviews`}>
            {e.reviewId ? "Your review" : "Leave a review"}
          </Button>
        )}
      </div>
    </article>
  );
}
