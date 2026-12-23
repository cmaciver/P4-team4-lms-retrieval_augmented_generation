import type { LessonDraft } from "@/features/utils/content.editor";
import { ContentLessonTypeIcon } from "@/components/atoms/ContentLessonTypeIcon/ContentLessonTypeIcon";
import { IconButton } from "@/components/atoms/IconButton/IconButton";
import styles from "./ContentEditorLessonRow.module.css";

/*
 * MOLECULE: ContentEditorLessonRow — one lesson in the trainer's structure list.
 * Clicking the row selects it (the form on the right then edits it);
 * the ↑ ↓ buttons move it within its module.
 */
type ContentEditorLessonRowProps = {
  lesson: LessonDraft;
  selected: boolean;
  showError: boolean;
  isFirst: boolean;
  isLast: boolean;
  onSelect: () => void;
  onMove: (direction: -1 | 1) => void;
};

function describe(lesson: LessonDraft) {
  if (lesson.type === "assessment") return "Assessment · edited on the Assessments page";
  const type = lesson.type[0].toUpperCase() + lesson.type.slice(1);
  const parts = [type, `${lesson.durationMin || "?"} min`];
  if (lesson.optional) parts.push("Optional");
  return parts.join(" · ");
}

export function ContentEditorLessonRow({ lesson, selected, showError, isFirst, isLast, onSelect, onMove }: ContentEditorLessonRowProps) {
  return (
    <li className={styles.row} data-selected={selected ? "true" : undefined}>
      <button type="button" className={styles.select} onClick={onSelect} aria-current={selected ? "true" : undefined}>
        <ContentLessonTypeIcon type={lesson.type} />
        <span className={styles.text}>
          <span className={styles.title}>{lesson.title.trim() || "Untitled lesson"}</span>
          <span className={styles.meta}>{describe(lesson)}</span>
        </span>
        {showError && <span className={styles.errorTag}>Needs fixing</span>}
      </button>
      <IconButton label="Move lesson up" onClick={() => onMove(-1)} disabled={isFirst}>
        ↑
      </IconButton>
      <IconButton label="Move lesson down" onClick={() => onMove(1)} disabled={isLast}>
        ↓
      </IconButton>
    </li>
  );
}
