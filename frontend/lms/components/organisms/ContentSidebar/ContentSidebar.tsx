import Link from "next/link";
import styles from "./ContentSidebar.module.css";

/*
 * ORGANISM: ContentSidebar — the left menu inside a course.
 * Overview / Assessments / Reviews pages belong to other modules (M2/M4/M5);
 * we only link to them.
 * "Edit content" is trainer-only, so it only shows when `canEdit` is true.
 * (Sprint 2: canEdit will come from the logged-in user's role, from M1.)
 */
export type CourseSection = "overview" | "modules" | "edit" | "assessments" | "reviews";

const sections: { id: CourseSection; label: string; trainerOnly?: boolean }[] = [
  { id: "overview", label: "Overview" },
  { id: "modules", label: "Modules" },
  { id: "edit", label: "Edit content", trainerOnly: true },
  { id: "assessments", label: "Assessments" },
  { id: "reviews", label: "Reviews" },
];

type ContentSidebarProps = {
  courseId: string;
  courseTitle: string;
  active: CourseSection;
  canEdit?: boolean;
};

export function ContentSidebar({ courseId, courseTitle, active, canEdit = false }: ContentSidebarProps) {
  return (
    <nav className={styles.sidebar}>
      <p className={styles.heading}>{courseTitle}</p>
      <ul className={styles.list}>
        {sections
          .filter((s) => canEdit || !s.trainerOnly)
          .map((s) => (
          <li key={s.id}>
            <Link
              href={`/courses/${courseId}/${s.id}`}
              className={styles.link}
              // aria-current tells screen readers (and our CSS) which one is active
              aria-current={s.id === active ? "page" : undefined}
            >
              {s.label}
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}
