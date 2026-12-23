import Link from "next/link";
import type { CourseSummary } from "@/features/types/api.types";
import { Badge, type BadgeTone } from "@/components/atoms/Badge/Badge";
import { formatDate } from "@/features/utils/format";
import styles from "./CourseTable.module.css";

/*
 * ORGANISM: CourseTable (M2) — courses as rows, for the trainer dashboard and the admin course list.
 * `actions` renders the buttons at the end of each row.
 */
const statusTone: Record<CourseSummary["status"], BadgeTone> = { PUBLISHED: "success", DRAFT: "warning", ARCHIVED: "neutral" };

type Props = {
  courses: CourseSummary[];
  showTrainer?: boolean;
  actions?: (course: CourseSummary) => React.ReactNode;
};

export function CourseTable({ courses, showTrainer = false, actions }: Props) {
  return (
    <div className={styles.wrapper}>
      <table className={styles.table}>
        <thead>
          <tr>
            <th>Course</th>
            {showTrainer && <th>Trainer</th>}
            <th>Status</th>
            <th className={styles.num}>Learners</th>
            <th className={styles.num}>Rating</th>
            <th>Updated</th>
            {actions && <th />}
          </tr>
        </thead>
        <tbody>
          {courses.map((c) => (
            <tr key={c.courseId}>
              <td>
                <Link href={`/courses/${c.courseId}/overview`} className={styles.title}>
                  {c.title}
                </Link>
                {c.category && <span className={styles.category}>{c.category}</span>}
              </td>
              {showTrainer && <td>{c.trainerName}</td>}
              <td>
                <Badge tone={statusTone[c.status]}>{c.status.toLowerCase()}</Badge>
              </td>
              <td className={styles.num}>{c.enrollmentCount}</td>
              <td className={styles.num}>{c.averageRating !== null ? `★ ${c.averageRating.toFixed(1)}` : "—"}</td>
              <td className={styles.muted}>{formatDate(c.updatedAt)}</td>
              {actions && <td className={styles.actions}>{actions(c)}</td>}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
