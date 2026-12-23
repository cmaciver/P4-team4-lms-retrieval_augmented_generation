import type { CourseModule } from "@/features/types/content.types";
import { getModuleProgress, itemHref } from "@/features/utils/content.progress";
import { ContentModuleHeader } from "@/components/molecules/ContentModuleHeader/ContentModuleHeader";
import { ContentLessonRow } from "@/components/molecules/ContentLessonRow/ContentLessonRow";
import styles from "./ContentModuleAccordion.module.css";

/*
 * ORGANISM: ContentModuleAccordion — one module card: header + list of lessons.
 * "Accordion" = a section that opens/closes. Whether it's open is decided
 * by the parent (ContentModuleList) so "Collapse all" can control every card.
 */
type Props = {
  module: CourseModule;
  courseId: string;
  isOpen: boolean;
  onToggle: () => void;
};

export function ContentModuleAccordion({ module, courseId, isOpen, onToggle }: Props) {
  const { done, total } = getModuleProgress(module);

  return (
    <section className={styles.card}>
      <ContentModuleHeader
        number={module.number}
        title={module.title}
        done={done}
        total={total}
        isOpen={isOpen}
        onToggle={onToggle}
      />

      {/* `&&` means: only render the list when isOpen is true */}
      {isOpen && (
        <div>
          {module.lessons.map((lesson) => (
            <ContentLessonRow key={lesson.id} lesson={lesson} href={itemHref(courseId, lesson)} />
          ))}
        </div>
      )}
    </section>
  );
}
