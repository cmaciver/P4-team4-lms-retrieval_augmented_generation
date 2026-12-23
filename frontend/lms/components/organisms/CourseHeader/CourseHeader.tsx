import type { CourseDetail } from "@/features/types/api.types";
import { Badge } from "@/components/atoms/Badge/Badge";
import { Stars } from "@/components/atoms/Stars/Stars";
import styles from "./CourseHeader.module.css";

/* ORGANISM: CourseHeader (M2) — course title, trainer, rating and the key numbers. */
export function CourseHeader({ course, actions }: { course: CourseDetail; actions?: React.ReactNode }) {
  const hours = Math.floor(course.totalMinutes / 60);
  const minutes = course.totalMinutes % 60;
  return (
    <header className={styles.header}>
      <div className={styles.tags}>
        {course.category && <span className={styles.category}>{course.category}</span>}
        {course.status !== "PUBLISHED" && (
          <Badge tone={course.status === "DRAFT" ? "warning" : "neutral"}>{course.status.toLowerCase()}</Badge>
        )}
      </div>
      <h1 className={styles.title}>{course.title}</h1>
      <p className={styles.trainer}>Taught by {course.trainerName}</p>

      <div className={styles.stats}>
        <span className={styles.rating}>
          {course.averageRating !== null ? (
            <>
              <Stars value={course.averageRating} /> <strong>{course.averageRating.toFixed(1)}</strong>
              <span className={styles.muted}>({course.reviewCount} reviews)</span>
            </>
          ) : (
            <span className={styles.muted}>No reviews yet</span>
          )}
        </span>
        <span>{course.modules.length} modules</span>
        <span>{course.lessonCount} lessons</span>
        <span>{hours ? `${hours}h ` : ""}{minutes}m total</span>
        <span>{course.enrollmentCount} learners</span>
      </div>

      {actions && <div className={styles.actions}>{actions}</div>}
    </header>
  );
}
