import type { LessonType } from "@/features/types/content.types";
import { EDITABLE_TYPES } from "@/features/utils/content.editor";
import styles from "./ContentLessonTypePicker.module.css";

/*
 * MOLECULE: ContentLessonTypePicker — a row of toggle buttons (Video / Reading /
 * Document / Link). Only one can be selected. It doesn't remember anything
 * itself: the parent passes the current `value` and gets told via
 * `onChange` when the trainer picks another one ("controlled component").
 */
type ContentLessonTypePickerProps = {
  value: LessonType;
  onChange: (type: LessonType) => void;
};

export function ContentLessonTypePicker({ value, onChange }: ContentLessonTypePickerProps) {
  return (
    <div className={styles.picker} role="group" aria-label="Lesson type">
      {EDITABLE_TYPES.map((t) => (
        <button
          key={t.value}
          type="button"
          className={styles.option}
          aria-pressed={t.value === value}
          onClick={() => onChange(t.value)}
        >
          {t.label}
        </button>
      ))}
    </div>
  );
}
