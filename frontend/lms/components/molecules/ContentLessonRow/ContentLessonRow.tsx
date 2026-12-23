import Link from "next/link";
import type { Lesson } from "@/features/types/content.types";
import { formatLessonMeta } from "@/features/utils/content.lessons";
import { ContentLessonTypeIcon } from "@/components/atoms/ContentLessonTypeIcon/ContentLessonTypeIcon";
import { StatusIcon } from "@/components/atoms/StatusIcon/StatusIcon";
import { Badge } from "@/components/atoms/Badge/Badge";
import styles from "./ContentLessonRow.module.css";

/*
 * MOLECULE: ContentLessonRow — one clickable lesson line.
 * Combines 3 atoms: type icon (left), title + details (middle), status (right).
 */
export function ContentLessonRow({ lesson, href }: { lesson: Lesson; href: string }) {
  const meta = formatLessonMeta(lesson); // e.g. "Video · 12 min · Optional"

  return (
    // data-status is read by the CSS to color the left border
    <Link href={href} className={styles.row} data-status={lesson.status}>
      <ContentLessonTypeIcon type={lesson.type} />

      <span className={styles.text}>
        <span className={styles.title}>{lesson.title}</span>
        <span className={styles.meta}>{meta}</span>
      </span>

      {/* "In progress" gets a badge; everything else gets a check/circle */}
      {lesson.status === "in-progress" ? (
        <Badge tone="info">In progress</Badge>
      ) : (
        <StatusIcon done={lesson.status === "complete"} />
      )}
    </Link>
  );
}
