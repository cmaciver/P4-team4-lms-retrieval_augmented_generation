import type { LessonType } from "@/features/types/content.types";
import styles from "./ContentLessonTypeIcon.module.css";

/*
 * ATOM: ContentLessonTypeIcon — the small square icon on each lesson row.
 * We keep one drawing per lesson type in an object and look it up by type.
 */
const paths: Record<LessonType, React.ReactNode> = {
  reading: <path d="M5 7h14M5 12h14M5 17h9" />,
  video: (
    <>
      <rect x="3" y="7" width="12" height="10" rx="2" />
      <path d="M15 11l5-3v8l-5-3" />
    </>
  ),
  document: (
    <>
      <path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z" />
      <path d="M14 3v5h5M9 13h6M9 17h6" />
    </>
  ),
  link: (
    <>
      <path d="M10 13a4.5 4.5 0 0 0 6.8.5l2.7-2.7a4.5 4.5 0 0 0-6.4-6.4l-1.5 1.5" />
      <path d="M14 11a4.5 4.5 0 0 0-6.8-.5l-2.7 2.7a4.5 4.5 0 0 0 6.4 6.4l1.5-1.5" />
    </>
  ),
  assessment: (
    <>
      <rect x="4" y="4" width="16" height="16" rx="2" />
      <path d="M8.5 12l2.5 2.5 4.5-5" />
    </>
  ),
};

export function ContentLessonTypeIcon({ type }: { type: LessonType }) {
  // assessments get the orange style, everything else the purple one
  const tone = type === "assessment" ? styles.assessment : styles.content;
  return (
    <span className={`${styles.box} ${tone}`}>
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
        {paths[type]}
      </svg>
    </span>
  );
}
