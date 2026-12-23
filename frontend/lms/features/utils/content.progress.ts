import type { Course, CourseModule, Lesson } from "@/features/types/content.types";

/*
 * PROGRESS RULES — plain functions, no UI.
 * ----------------------------------------
 * Keeping the math out of the components makes it easy to unit test later
 * and easy to change if the team decides on different rules.
 *
 * NOTE: the mockup counts things two different ways:
 *   - top bar: "4 of 9 required lessons" -> skips optional items AND quizzes
 *   - Module 2: "1 / 4 done"             -> skips optional items, counts the quiz
 * We copy the mockup for now. Confirm the real rule with the team / M4.
 */

const isRequired = (lesson: Lesson) => !lesson.optional;
const isDone = (lesson: Lesson) => lesson.status === "complete";

export function getCourseProgress(course: Course) {
  const required = course.modules
    .flatMap((m) => m.lessons) // all lessons from all modules in one list
    .filter((l) => isRequired(l) && l.type !== "assessment");

  const done = required.filter(isDone).length;
  const total = required.length;
  const percent = total === 0 ? 0 : Math.round((done / total) * 100);
  return { done, total, percent };
}

export function getModuleProgress(module: CourseModule) {
  const required = module.lessons.filter(isRequired);
  return { done: required.filter(isDone).length, total: required.length };
}

// The lesson the "Resume" button should jump to: whatever is in progress,
// otherwise the first thing not started yet.
export function findResumeLesson(course: Course): Lesson | undefined {
  const all = course.modules.flatMap((m) => m.lessons).filter((l) => !l.optional);
  return all.find((l) => l.status === "in-progress") ?? all.find((l) => l.status === "not-started");
}

export const lessonHref = (courseId: string, lessonId: string) =>
  `/courses/${courseId}/lessons/${lessonId}`;

// Where a row in the module list goes: assessments carry their own href, lessons open the lesson page.
export const itemHref = (courseId: string, item: Lesson) => item.href ?? lessonHref(courseId, item.id);
