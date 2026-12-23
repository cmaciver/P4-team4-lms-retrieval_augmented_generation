import type { Course, LessonType } from "@/features/types/content.types";

/*
 * EDITOR LOGIC for the trainer's Edit Lesson page.
 * ------------------------------------------------
 * Everything here is plain TypeScript: no React, no HTML. Each function
 * takes the current list of modules and RETURNS A NEW LIST instead of
 * changing the old one. React only re-draws the screen when it gets a new
 * object, so "make a copy, change the copy" is the pattern to follow.
 *
 * Keeping this logic out of the components also makes it easy to unit-test.
 */

// A "draft" is the editable version of a lesson. Form inputs always give
// back text, so duration is kept as a string until we save.
export interface LessonDraft {
  id: string;
  title: string;
  type: LessonType;
  durationMin: string;
  optional: boolean;
  url: string;
  body: string;
}

export interface ModuleDraft {
  id: string;
  title: string;
  lessons: LessonDraft[];
}

// The lesson types a trainer can pick here. Assessments are created by M4.
export const EDITABLE_TYPES: { value: LessonType; label: string }[] = [
  { value: "video", label: "Video" },
  { value: "reading", label: "Reading" },
  { value: "document", label: "Document (PDF)" },
  { value: "link", label: "External link" },
];

// Turn the course we loaded into drafts the form can edit.
export function toDrafts(course: Course): ModuleDraft[] {
  return course.modules.map((m) => ({
    id: m.id,
    title: m.title,
    lessons: m.lessons.map((l) => ({
      id: l.id,
      title: l.title,
      type: l.type,
      durationMin: l.durationMin === undefined ? "" : String(l.durationMin),
      optional: l.optional ?? false,
      url: l.url ?? "",
      body: l.body ?? "",
    })),
  }));
}

/* ---------- validation ---------- */

export type LessonErrors = Partial<Record<"title" | "durationMin" | "url" | "body", string>>;

export const MAX_TITLE_LENGTH = 120;
export const MAX_DURATION_MIN = 600;
// content-service limits
export const MAX_URL_LENGTH = 500;
export const MAX_BODY_LENGTH = 20000;

export function validateLesson(lesson: LessonDraft): LessonErrors {
  // Assessments are edited on M4's page, so there's nothing to check here.
  if (lesson.type === "assessment") return {};

  const errors: LessonErrors = {};

  if (!lesson.title.trim()) errors.title = "Enter a lesson title.";
  else if (lesson.title.length > MAX_TITLE_LENGTH) errors.title = `Keep the title under ${MAX_TITLE_LENGTH} characters.`;

  const duration = lesson.durationMin.trim();
  if (!/^\d+$/.test(duration) || Number(duration) < 1 || Number(duration) > MAX_DURATION_MIN) {
    errors.durationMin = `Enter whole minutes from 1 to ${MAX_DURATION_MIN}.`;
  }

  if (lesson.type === "reading") {
    if (!lesson.body.trim()) errors.body = "Write the lesson text.";
    else if (lesson.body.length > MAX_BODY_LENGTH) errors.body = `Keep the text under ${MAX_BODY_LENGTH} characters.`;
  } else if (!lesson.url.trim()) {
    errors.url = "Enter a URL.";
  } else if (!/^https?:\/\/\S+$/.test(lesson.url.trim())) {
    errors.url = "The URL must start with http:// or https://";
  } else if (lesson.url.trim().length > MAX_URL_LENGTH) {
    errors.url = `Keep the URL under ${MAX_URL_LENGTH} characters.`;
  }

  return errors;
}

export function isValid(lesson: LessonDraft): boolean {
  return Object.keys(validateLesson(lesson)).length === 0;
}

export function countInvalidLessons(modules: ModuleDraft[]): number {
  return modules.flatMap((m) => m.lessons).filter((l) => !isValid(l)).length;
}

/* ---------- finding ---------- */

export function findLesson(modules: ModuleDraft[], lessonId: string | null) {
  for (let moduleIndex = 0; moduleIndex < modules.length; moduleIndex++) {
    const lesson = modules[moduleIndex].lessons.find((l) => l.id === lessonId);
    if (lesson) return { lesson, module: modules[moduleIndex], moduleIndex };
  }
  return null;
}

/* ---------- changes (each returns a new list) ---------- */

// Swap an item with its neighbour. direction -1 = up, +1 = down.
export function moveItem<T>(items: T[], index: number, direction: -1 | 1): T[] {
  const target = index + direction;
  if (target < 0 || target >= items.length) return items; // already at the edge
  const copy = [...items];
  [copy[index], copy[target]] = [copy[target], copy[index]];
  return copy;
}

export function moveModule(modules: ModuleDraft[], moduleIndex: number, direction: -1 | 1) {
  return moveItem(modules, moduleIndex, direction);
}

export function moveLesson(modules: ModuleDraft[], moduleId: string, lessonIndex: number, direction: -1 | 1) {
  return modules.map((m) => (m.id === moduleId ? { ...m, lessons: moveItem(m.lessons, lessonIndex, direction) } : m));
}

export function renameModule(modules: ModuleDraft[], moduleId: string, title: string) {
  return modules.map((m) => (m.id === moduleId ? { ...m, title } : m));
}

export function updateLesson(modules: ModuleDraft[], lessonId: string, changes: Partial<LessonDraft>) {
  return modules.map((m) => ({
    ...m,
    lessons: m.lessons.map((l) => (l.id === lessonId ? { ...l, ...changes } : l)),
  }));
}

export function deleteLesson(modules: ModuleDraft[], lessonId: string) {
  return modules.map((m) => ({ ...m, lessons: m.lessons.filter((l) => l.id !== lessonId) }));
}

export function newLesson(id: string): LessonDraft {
  return { id, title: "", type: "video", durationMin: "10", optional: false, url: "", body: "" };
}

export function addLesson(modules: ModuleDraft[], moduleId: string, lesson: LessonDraft) {
  return modules.map((m) => (m.id === moduleId ? { ...m, lessons: [...m.lessons, lesson] } : m));
}

export function addModule(modules: ModuleDraft[], moduleId: string, firstLesson: LessonDraft) {
  return [...modules, { id: moduleId, title: "New module", lessons: [firstLesson] }];
}
