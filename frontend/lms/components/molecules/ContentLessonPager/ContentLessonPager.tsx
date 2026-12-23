import Link from "next/link";
import type { Lesson } from "@/features/types/content.types";
import { itemHref } from "@/features/utils/content.progress";
import styles from "./ContentLessonPager.module.css";

/*
 * MOLECULE: ContentLessonPager — "← Previous" and "Next →" cards at the bottom.
 * If there is no previous/next lesson (first or last in the course),
 * that side is left empty.
 */
type ContentLessonPagerProps = {
  courseId: string;
  prev?: Lesson;
  next?: Lesson;
};

export function ContentLessonPager({ courseId, prev, next }: ContentLessonPagerProps) {
  return (
    <nav className={styles.pager} aria-label="Lesson navigation">
      {prev ? (
        <Link href={itemHref(courseId, prev)} className={styles.card}>
          <span className={styles.label}>← Previous</span>
          <span className={styles.title}>{prev.title}</span>
        </Link>
      ) : (
        <span /> // empty spacer keeps "Next" on the right
      )}

      {next && (
        <Link href={itemHref(courseId, next)} className={`${styles.card} ${styles.next}`}>
          <span className={styles.label}>Next →</span>
          <span className={styles.title}>{next.title}</span>
        </Link>
      )}
    </nav>
  );
}
