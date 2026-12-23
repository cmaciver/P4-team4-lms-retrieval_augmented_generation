import Link from "next/link";
import type { CourseSummary } from "@/features/types/api.types";
import { Badge } from "@/components/atoms/Badge/Badge";
import { Stars } from "@/components/atoms/Stars/Stars";
import styles from "./CourseCard.module.css";

/*
 * ORGANISM: CourseCard (M2) — one course in the catalogue.
 * The colored strip is picked from the category so the same category always looks the same.
 */
const STRIPES = ["#1d4ed8", "#15803d", "#7c3aed", "#c2410c", "#0e7490", "#be185d"];

function stripeFor(category: string | null) {
  const text = category ?? "";
  let hash = 0;
  for (const ch of text) hash = (hash * 31 + ch.charCodeAt(0)) >>> 0;
  return STRIPES[hash % STRIPES.length];
}

export function CourseCard({ course, showStatus = false }: { course: CourseSummary; showStatus?: boolean }) {
  return (
    <Link href={`/courses/${course.courseId}/overview`} className={styles.card}>
      <span className={styles.stripe} style={{ background: stripeFor(course.category) }} />
      <div className={styles.body}>
        <div className={styles.tags}>
          {course.category && <span className={styles.category}>{course.category}</span>}
          {showStatus && course.status !== "PUBLISHED" && (
            <Badge tone={course.status === "DRAFT" ? "warning" : "neutral"}>{course.status.toLowerCase()}</Badge>
          )}
        </div>
        <h3 className={styles.title}>{course.title}</h3>
        <p className={styles.description}>{course.description}</p>
        <p className={styles.trainer}>by {course.trainerName}</p>
        <div className={styles.footer}>
          <span className={styles.rating}>
            {course.averageRating !== null ? (
              <>
                <Stars value={course.averageRating} size={14} /> {course.averageRating.toFixed(1)}
                <span className={styles.muted}>({course.reviewCount})</span>
              </>
            ) : (
              <span className={styles.muted}>No reviews yet</span>
            )}
          </span>
          <span className={styles.muted}>
            {course.enrollmentCount} learners
          </span>
        </div>
      </div>
    </Link>
  );
}
