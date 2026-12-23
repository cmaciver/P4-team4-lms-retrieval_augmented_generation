import type { LessonDraft, LessonErrors } from "@/features/utils/content.editor";
import { MAX_DURATION_MIN } from "@/features/utils/content.editor";
import { Button } from "@/components/atoms/Button/Button";
import { FormField } from "@/components/molecules/FormField/FormField";
import { ContentLessonTypePicker } from "@/components/molecules/ContentLessonTypePicker/ContentLessonTypePicker";
import styles from "./ContentEditorLessonForm.module.css";

/*
 * ORGANISM: ContentEditorLessonForm — the right column of the Edit Lesson page.
 * Edits ONE lesson. Every keystroke calls onChange({ field: newValue }),
 * and the parent stores it, so the list on the left updates right away.
 *
 * Which fields show depends on the type: a reading lesson gets a big text
 * box (the `body` column), every other type gets a URL box.
 */
const URL_TEXT: Record<string, { label: string; hint: string }> = {
  video: { label: "Video URL", hint: "Paste a YouTube or Vimeo link. Only this URL is stored in the database, not the video file." },
  document: { label: "Document URL", hint: "Link to the file, for example a PDF in shared storage." },
  link: { label: "Link URL", hint: "Opens in a new tab for the learner." },
};

type ContentEditorLessonFormProps = {
  courseId: string;
  lesson: LessonDraft | null;
  moduleLabel: string;
  errors: LessonErrors; // empty until the trainer presses Save
  onChange: (changes: Partial<LessonDraft>) => void;
  onDelete: () => void;
};

export function ContentEditorLessonForm({ courseId, lesson, moduleLabel, errors, onChange, onDelete }: ContentEditorLessonFormProps) {
  if (!lesson) {
    return (
      <section className={styles.panel}>
        <p className={styles.empty}>Pick a lesson on the left to edit it, or add a new one.</p>
      </section>
    );
  }

  // Assessments belong to M4, so we only point the trainer there.
  if (lesson.type === "assessment") {
    return (
      <section className={styles.panel} aria-labelledby="details-heading">
        <span className={styles.eyebrow}>{moduleLabel}</span>
        <h2 id="details-heading" className={styles.heading}>
          {lesson.title}
        </h2>
        <p className={styles.note}>
          Assessments are set up on the Assessments page. You can still move this one up or down in the list.
        </p>
        <div>
          <Button href={`/courses/${courseId}/assessments`}>Go to Assessments</Button>
        </div>
      </section>
    );
  }

  const urlText = URL_TEXT[lesson.type];
  // tells screen readers where the error message is (only when there is one)
  const describedBy = (field: keyof LessonErrors) => (errors[field] ? `lesson-${field}-error` : undefined);

  return (
    <section className={styles.panel} aria-labelledby="details-heading">
      <div>
        <span className={styles.eyebrow}>{moduleLabel}</span>
        <h2 id="details-heading" className={styles.heading}>
          Lesson details
        </h2>
      </div>

      <FormField label="Title" htmlFor="lesson-title" required error={errors.title}>
        <input
          id="lesson-title"
          type="text"
          value={lesson.title}
          onChange={(e) => onChange({ title: e.target.value })}
          aria-invalid={!!errors.title}
          aria-describedby={describedBy("title")}
        />
      </FormField>

      <div className={styles.group}>
        <span className={styles.groupLabel}>Lesson type</span>
        <ContentLessonTypePicker value={lesson.type} onChange={(type) => onChange({ type })} />
        <span className={styles.hint}>Assessments are created on the Assessments page, not here.</span>
      </div>

      {lesson.type === "reading" ? (
        <FormField
          label="Lesson text"
          htmlFor="lesson-body"
          required
          error={errors.body}
          hint="Leave a blank line between paragraphs."
        >
          <textarea
            id="lesson-body"
            rows={8}
            value={lesson.body}
            onChange={(e) => onChange({ body: e.target.value })}
            aria-invalid={!!errors.body}
            aria-describedby={describedBy("body")}
          />
        </FormField>
      ) : (
        <FormField label={urlText.label} htmlFor="lesson-url" required error={errors.url} hint={urlText.hint}>
          <input
            id="lesson-url"
            type="url"
            placeholder="https://"
            value={lesson.url}
            onChange={(e) => onChange({ url: e.target.value })}
            aria-invalid={!!errors.url}
            aria-describedby={describedBy("url")}
          />
        </FormField>
      )}

      <div className={styles.row}>
        <div className={styles.duration}>
          <FormField label="Duration (minutes)" htmlFor="lesson-durationMin" required error={errors.durationMin}>
            <input
              id="lesson-durationMin"
              type="number"
              min={1}
              max={MAX_DURATION_MIN}
              value={lesson.durationMin}
              onChange={(e) => onChange({ durationMin: e.target.value })}
              aria-invalid={!!errors.durationMin}
              aria-describedby={describedBy("durationMin")}
            />
          </FormField>
        </div>
        <label className={styles.checkbox}>
          <input type="checkbox" checked={lesson.optional} onChange={(e) => onChange({ optional: e.target.checked })} />
          Optional (doesn&apos;t count toward progress)
        </label>
      </div>

      <div className={styles.footer}>
        <Button variant="danger" onClick={onDelete}>
          Delete lesson
        </Button>
        <span className={styles.hint}>Changes show in the list on the left right away.</span>
      </div>
    </section>
  );
}
