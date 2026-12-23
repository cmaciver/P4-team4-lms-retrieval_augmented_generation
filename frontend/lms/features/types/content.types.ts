/*
 * M3 CONTENT TYPES — the "shape" of course content data.
 * -----------------------------------------------------
 * TypeScript types don't do anything at runtime; they just let the editor
 * warn you if you misspell a field or pass the wrong thing to a component.
 * These are the shapes the UI uses. features/services/content.service.ts
 * builds them from the API's JSON (see api.types.ts).
 */

export type LessonType = "reading" | "video" | "document" | "link" | "assessment";

export type LessonStatus = "complete" | "in-progress" | "not-started";

export interface Lesson {
  id: string;
  title: string;
  type: LessonType;
  status: LessonStatus;
  durationMin?: number; // "?" means optional: assessments don't have one
  optional?: boolean; // optional lessons don't count toward progress
  details?: string; // extra text, e.g. "10 questions · 3 attempts left"
  description?: string; // not shown or edited yet, but kept when a trainer saves
  body?: string; // reading text; paragraphs separated by a blank line
  url?: string; // where the video / document / external link lives
  href?: string; // where the row links to, when it isn't a lesson page (assessments)
}

export interface CourseModule {
  id: string;
  number: number;
  title: string;
  description?: string; // kept when a trainer saves, like Lesson.description
  lessons: Lesson[];
}

export interface Course {
  id: string;
  title: string;
  color?: string;
  description?: string;
  modules: CourseModule[];
}
