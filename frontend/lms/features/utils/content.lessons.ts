import type { Course, CourseModule, Lesson } from "@/features/types/content.types";

/*
 * LESSON HELPERS — plain functions, no UI.
 */

// Turns a lesson into "Video · 12 min · Optional". Used by ContentLessonRow and the
// View Lesson header so both always describe a lesson the same way.
const typeLabels: Record<Lesson["type"], string> = {
  reading: "Reading",
  video: "Video",
  document: "Document",
  link: "Link",
  assessment: "Assessment",
};

export function formatLessonMeta(lesson: Lesson): string {
  return [
    typeLabels[lesson.type],
    lesson.durationMin && `${lesson.durationMin} min`,
    lesson.details,
    lesson.optional && "Optional",
  ]
    .filter(Boolean) // drop the parts that are missing
    .join(" · ");
}

/*
 * Finds a lesson by id and also returns what's around it:
 * which module it's in, and the previous/next lesson in the whole course
 * (so "Next" at the end of Module 1 goes to the start of Module 2).
 * Returns null if the id doesn't exist -> the page shows a 404.
 */
export type LessonContext = {
  lesson: Lesson;
  module: CourseModule;
  prev?: Lesson;
  next?: Lesson;
};

export function findLessonContext(course: Course, lessonId: string): LessonContext | null {
  // One flat list of every lesson, each remembering its module
  const all = course.modules.flatMap((module) => module.lessons.map((lesson) => ({ lesson, module })));

  const index = all.findIndex((item) => item.lesson.id === lessonId);
  if (index === -1) return null;

  return {
    ...all[index],
    prev: all[index - 1]?.lesson, // "?." = undefined if there is no previous one
    next: all[index + 1]?.lesson,
  };
}
