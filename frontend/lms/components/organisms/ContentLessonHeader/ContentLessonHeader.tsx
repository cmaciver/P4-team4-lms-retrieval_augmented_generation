import type { CourseModule, Lesson } from "@/features/types/content.types";
import { formatLessonMeta } from "@/features/utils/content.lessons";
import { ContentLessonTypeIcon } from "@/components/atoms/ContentLessonTypeIcon/ContentLessonTypeIcon";
import styles from "./ContentLessonHeader.module.css";

/*
 * ORGANISM: ContentLessonHeader — which module we're in, the lesson title,
 * and a line like "Video · 10 min".
 */
export function ContentLessonHeader({ lesson, module }: { lesson: Lesson; module: CourseModule }) {
  return (
    <header className={styles.header}>
      <p className={styles.eyebrow}>
        Module {module.number} · {module.title}
      </p>
      <h1 className={styles.title}>{lesson.title}</h1>
      <div className={styles.meta}>
        <ContentLessonTypeIcon type={lesson.type} />
        <span>{formatLessonMeta(lesson)}</span>
      </div>
    </header>
  );
}
