import type { CourseLearner } from "@/features/types/api.types";
import { Badge } from "@/components/atoms/Badge/Badge";
import { ProgressBar } from "@/components/atoms/ProgressBar/ProgressBar";
import { formatDate } from "@/features/utils/format";
import styles from "./EnrollmentLearnerTable.module.css";

/* ORGANISM: EnrollmentLearnerTable (M4) — who's enrolled in a course and how far they've got. */
export function EnrollmentLearnerTable({ learners }: { learners: CourseLearner[] }) {
  return (
    <div className={styles.wrapper}>
      <table className={styles.table}>
        <thead>
          <tr>
            <th>Learner</th>
            <th>Status</th>
            <th>Progress</th>
            <th>Enrolled</th>
            <th>Completed</th>
          </tr>
        </thead>
        <tbody>
          {learners.map((l) => (
            <tr key={l.enrollmentId}>
              <td>
                <span className={styles.name}>{l.learnerName}</span>
                <span className={styles.email}>{l.email}</span>
              </td>
              <td>
                <Badge tone={l.status === "COMPLETED" ? "success" : l.status === "CONFIRMED" ? "info" : "neutral"}>
                  {l.status.toLowerCase()}
                </Badge>
              </td>
              <td className={styles.progress}>
                <ProgressBar value={l.progressPercent} /> <span>{l.progressPercent}%</span>
              </td>
              <td className={styles.muted}>{formatDate(l.enrolledAt)}</td>
              <td className={styles.muted}>{formatDate(l.completedAt)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
