"use client";

import { useState } from "react";
import type { Course } from "@/features/types/content.types";
import {
  addLesson,
  addModule,
  countInvalidLessons,
  deleteLesson,
  findLesson,
  moveLesson,
  moveModule,
  newLesson,
  renameModule,
  toDrafts,
  updateLesson,
  validateLesson,
  type LessonDraft,
  type ModuleDraft,
} from "@/features/utils/content.editor";
import { Button } from "@/components/atoms/Button/Button";
import { ContentEditorOutline } from "@/components/organisms/ContentEditorOutline/ContentEditorOutline";
import { ContentEditorLessonForm } from "@/components/organisms/ContentEditorLessonForm/ContentEditorLessonForm";
import styles from "./ContentEditor.module.css";

/*
 * ORGANISM: ContentEditor — the "brain" of the Edit Lesson page.
 * ---------------------------------------------------------------------
 * "use client" because it remembers things while you click and type
 * (that's what useState is for, and it only works in the browser).
 *
 * It keeps four pieces of state:
 *   modules   – the editable copy of the course (changes as you edit)
 *   selectedId – which lesson the form on the right is showing
 *   triedSave – becomes true the first time you press Save; only then do
 *               we show red errors (so a brand-new lesson isn't red at once)
 *   saved     – shows the green "Changes saved" message
 *
 * The two columns (ContentEditorOutline and ContentEditorLessonForm) just
 * display what they're given and call back up here when something changes.
 */
type ContentEditorProps = {
  course: Course;
  // Sends the edited modules to the server. Throw an Error to show its message.
  onSave: (modules: ModuleDraft[]) => Promise<void>;
};

export function ContentEditor({ course, onSave }: ContentEditorProps) {
  const [modules, setModules] = useState<ModuleDraft[]>(() => toDrafts(course));
  const [selectedId, setSelectedId] = useState<string | null>(course.modules[0]?.lessons[0]?.id ?? null);
  const [triedSave, setTriedSave] = useState(false);
  const [saved, setSaved] = useState(false);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);

  // Every edit goes through here, so the "saved" message disappears
  // as soon as there are new unsaved changes.
  function edit(next: ModuleDraft[]) {
    setModules(next);
    setSaved(false);
  }

  const selected = findLesson(modules, selectedId);
  const invalidCount = countInvalidLessons(modules);

  function handleAddLesson(moduleId: string) {
    const lesson = newLesson(crypto.randomUUID());
    edit(addLesson(modules, moduleId, lesson));
    setSelectedId(lesson.id);
  }

  function handleAddModule() {
    const lesson = newLesson(crypto.randomUUID());
    edit(addModule(modules, crypto.randomUUID(), lesson));
    setSelectedId(lesson.id);
  }

  function handleChangeLesson(changes: Partial<LessonDraft>) {
    if (selectedId) edit(updateLesson(modules, selectedId, changes));
  }

  function handleDeleteLesson() {
    if (!selectedId) return;
    edit(deleteLesson(modules, selectedId));
    setSelectedId(null);
  }

  async function handleSave() {
    setTriedSave(true);
    if (invalidCount > 0) return; // errors are now shown; don't save
    // The order of the arrays IS the new order of modules and lessons.
    setSaving(true);
    setSaveError(null);
    try {
      await onSave(modules);
      setSaved(true);
    } catch (err) {
      setSaveError(err instanceof Error ? err.message : "Saving failed.");
    } finally {
      setSaving(false);
    }
  }

  function handleDiscard() {
    setModules(toDrafts(course));
    setSelectedId(course.modules[0]?.lessons[0]?.id ?? null);
    setTriedSave(false);
    setSaved(false);
  }

  return (
    <div className={styles.wrapper}>
      <div className={styles.titleRow}>
        <div>
          <h1 className={styles.title}>Edit course content</h1>
          <p className={styles.subtitle}>Add, reorder and edit the modules and lessons learners see.</p>
        </div>
        <div className={styles.actions}>
          <Button onClick={handleDiscard}>Discard changes</Button>
          <Button variant="primary" onClick={handleSave} disabled={saving}>
            {saving ? "Saving…" : "Save changes"}
          </Button>
        </div>
      </div>

      {/* role="status" / role="alert" make screen readers announce these messages */}
      {saved && (
        <p role="status" className={styles.success}>
          Changes saved. Learners see the new content straight away.
        </p>
      )}
      {saveError && (
        <p role="alert" className={styles.error}>
          {saveError}
        </p>
      )}
      {triedSave && invalidCount > 0 && (
        <p role="alert" className={styles.error}>
          {invalidCount === 1 ? "1 lesson needs" : `${invalidCount} lessons need`} fixing before you can save. Look for &ldquo;Needs fixing&rdquo; in the
          list.
        </p>
      )}

      <div className={styles.columns}>
        <ContentEditorOutline
          modules={modules}
          selectedLessonId={selectedId}
          showErrors={triedSave}
          onSelectLesson={setSelectedId}
          onRenameModule={(id, title) => edit(renameModule(modules, id, title))}
          onMoveModule={(index, dir) => edit(moveModule(modules, index, dir))}
          onMoveLesson={(moduleId, index, dir) => edit(moveLesson(modules, moduleId, index, dir))}
          onAddLesson={handleAddLesson}
          onAddModule={handleAddModule}
        />
        <ContentEditorLessonForm
          courseId={course.id}
          lesson={selected?.lesson ?? null}
          moduleLabel={selected ? `Module ${selected.moduleIndex + 1} · ${selected.module.title}` : ""}
          errors={triedSave && selected ? validateLesson(selected.lesson) : {}}
          onChange={handleChangeLesson}
          onDelete={handleDeleteLesson}
        />
      </div>
    </div>
  );
}
