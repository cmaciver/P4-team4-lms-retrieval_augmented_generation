import { isValid, type ModuleDraft } from "@/features/utils/content.editor";
import { IconButton } from "@/components/atoms/IconButton/IconButton";
import { ContentEditorLessonRow } from "@/components/molecules/ContentEditorLessonRow/ContentEditorLessonRow";
import styles from "./ContentEditorOutline.module.css";

/*
 * ORGANISM: ContentEditorOutline — the left column of the Edit Lesson page.
 * Shows every module (title you can type in, ↑ ↓ to reorder) and its lessons.
 * It holds no state: every click is passed up to ContentEditor
 * through the on... functions, and it re-draws with the new `modules`.
 */
type ContentEditorOutlineProps = {
  modules: ModuleDraft[];
  selectedLessonId: string | null;
  showErrors: boolean;
  onSelectLesson: (lessonId: string) => void;
  onRenameModule: (moduleId: string, title: string) => void;
  onMoveModule: (moduleIndex: number, direction: -1 | 1) => void;
  onMoveLesson: (moduleId: string, lessonIndex: number, direction: -1 | 1) => void;
  onAddLesson: (moduleId: string) => void;
  onAddModule: () => void;
};

export function ContentEditorOutline({
  modules,
  selectedLessonId,
  showErrors,
  onSelectLesson,
  onRenameModule,
  onMoveModule,
  onMoveLesson,
  onAddLesson,
  onAddModule,
}: ContentEditorOutlineProps) {
  return (
    <section className={styles.column} aria-labelledby="structure-heading">
      <h2 id="structure-heading" className={styles.heading}>
        Course structure
      </h2>

      {modules.map((module, moduleIndex) => (
        <div key={module.id} className={styles.module}>
          <div className={styles.moduleHeader}>
            {/* the module number comes from its position, so it updates when you reorder */}
            <span className={styles.moduleNumber}>Module {moduleIndex + 1}</span>
            <input
              type="text"
              className={styles.moduleTitle}
              aria-label={`Module ${moduleIndex + 1} title`}
              value={module.title}
              onChange={(e) => onRenameModule(module.id, e.target.value)}
            />
            <IconButton label="Move module up" onClick={() => onMoveModule(moduleIndex, -1)} disabled={moduleIndex === 0}>
              ↑
            </IconButton>
            <IconButton label="Move module down" onClick={() => onMoveModule(moduleIndex, 1)} disabled={moduleIndex === modules.length - 1}>
              ↓
            </IconButton>
          </div>

          <ul className={styles.lessons}>
            {module.lessons.map((lesson, lessonIndex) => (
              <ContentEditorLessonRow
                key={lesson.id}
                lesson={lesson}
                selected={lesson.id === selectedLessonId}
                showError={showErrors && !isValid(lesson)}
                isFirst={lessonIndex === 0}
                isLast={lessonIndex === module.lessons.length - 1}
                onSelect={() => onSelectLesson(lesson.id)}
                onMove={(direction) => onMoveLesson(module.id, lessonIndex, direction)}
              />
            ))}
          </ul>

          <button type="button" className={styles.addLesson} onClick={() => onAddLesson(module.id)}>
            + Add lesson
          </button>
        </div>
      ))}

      <button type="button" className={styles.addModule} onClick={onAddModule}>
        + Add module
      </button>
    </section>
  );
}
