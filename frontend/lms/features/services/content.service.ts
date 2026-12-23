import { ApiError, apiFetch } from "./api.client";
import { fetchRawAssessments } from "./assessment.service";
import { fetchCourseDetail } from "./course.service";
import type {
  ApiLesson,
  ApiLessonType,
  ApiModule,
  AssessmentSummary,
  CourseDetail,
  CourseOutlineResponse,
  CourseProgressResponse,
  LessonSaveRequest,
  ModuleSaveRequest,
  ProgressStatus,
} from "@/features/types/api.types";
import type { Course, Lesson, LessonStatus, LessonType } from "@/features/types/content.types";
import type { ModuleDraft } from "@/features/utils/content.editor";

/*
 * M3 CONTENT SERVICE — the only place pages get course content from.
 * It calls content-service (GET /courses/{id}/modules + progress) and turns the
 * API's JSON into the Course shape the M3 components already use.
 * The API is described in contracts/openapi/content/openapi.json.
 */

const toUiType: Record<ApiLessonType, LessonType> = { VIDEO: "video", TEXT: "reading", DOCUMENT: "document", LINK: "link" };
export const toApiType: Partial<Record<LessonType, ApiLessonType>> = {
  video: "VIDEO",
  reading: "TEXT",
  document: "DOCUMENT",
  link: "LINK",
};

/** The course's modules and lessons. Anyone can read this; lessons stay locked until you enroll. */
export const fetchRawContent = (courseId: string | number) => apiFetch<CourseOutlineResponse>(`/courses/${courseId}/modules`);

/** My progress in a course. Only enrolled learners have any (403 for everyone else). */
export const fetchProgress = (courseId: string | number) => apiFetch<CourseProgressResponse>(`/courses/${courseId}/progress`);

/** A course ready to study. Throws a 403 ApiError if the lessons are locked for the caller. */
export async function fetchCourse(courseId: string): Promise<Course> {
  const outline = await fetchRawContent(courseId);
  if (!outline.canManage && !outline.enrolled) {
    throw new ApiError(403, "Enroll in this course to open its lessons.");
  }
  const [assessments, progress] = await Promise.all([
    // Quizzes come from another service. If it can't answer, still show the lessons.
    fetchRawAssessments(courseId).catch(() => []),
    outline.enrolled ? fetchProgress(courseId) : undefined,
  ]);
  return toCourse(outline, assessments, progress);
}

/**
 * Course details for the overview page. The catalog doesn't know about modules, lessons or progress
 * (it sends [], 0 and null), so fill those in from content-service.
 */
export async function fetchCourseOverview(courseId: string | number): Promise<CourseDetail> {
  const [detail, outline] = await Promise.all([fetchCourseDetail(courseId), fetchRawContent(courseId).catch(() => null)]);
  if (!outline) return detail;
  const [progress, assessments] = await Promise.all([
    outline.enrolled ? fetchProgress(courseId).catch(() => null) : null,
    outline.enrolled || outline.canManage ? fetchRawAssessments(courseId).catch(() => []) : [],
  ]);
  const lessons = outline.modules.flatMap((m) => m.lessons);
  return {
    ...detail,
    modules: outline.modules.map((m) => ({
      moduleId: m.id,
      title: m.title,
      sequenceNo: m.sequenceNo,
      lessonCount: m.lessons.length,
      assessmentCount: assessments.filter((a) => a.moduleId === m.id).length,
    })),
    lessonCount: lessons.length,
    totalMinutes: lessons.reduce((sum, l) => sum + (l.durationMinutes ?? 0), 0),
    viewer: { ...detail.viewer, progressPercent: progress?.percent ?? detail.viewer.progressPercent },
  };
}

export function toCourse(outline: CourseOutlineResponse, assessments: Omit<AssessmentSummary, "moduleTitle">[], progress?: CourseProgressResponse): Course {
  const statusOf = new Map(progress?.lessons.map((l) => [l.lessonId, l.status]));
  // The lesson to resume is "in progress" once the learner has started the course
  const started = progress?.lessons.some((l) => l.status !== "NOT_STARTED");
  const nextUp = started ? progress?.resumeLessonId : undefined;
  return {
    id: String(outline.courseId),
    title: outline.courseTitle,
    modules: outline.modules.map((m) => ({
      id: String(m.id),
      number: m.sequenceNo,
      title: m.title,
      description: m.description ?? undefined,
      lessons: [
        ...m.lessons.map((l) => toLesson(l, toUiStatus(statusOf.get(l.id), l.id === nextUp))),
        ...assessments
          .filter((a) => a.moduleId === m.id)
          .map<Lesson>((a) => ({
            id: `a${a.assessmentId}`,
            title: a.title,
            type: "assessment",
            status: a.passed ? "complete" : a.attemptCount > 0 ? "in-progress" : "not-started",
            details: [
              `${a.questionCount} questions`,
              `pass ${a.passScore}%`,
              a.bestScore !== null ? `best ${a.bestScore}%` : null,
              a.attemptsLeft !== null ? (a.attemptsLeft === 0 ? "no attempts left" : `${a.attemptsLeft} ${a.attemptsLeft === 1 ? "attempt" : "attempts"} left`) : null,
              a.status !== "PUBLISHED" ? a.status.toLowerCase() : null,
            ]
              .filter(Boolean)
              .join(" · "),
            href: `/assessments/${a.assessmentId}`,
          })),
      ],
    })),
  };
}

function toUiStatus(status: ProgressStatus | undefined, isNextUp: boolean): LessonStatus {
  if (status === "COMPLETED") return "complete";
  return status === "IN_PROGRESS" || isNextUp ? "in-progress" : "not-started";
}

function toLesson(l: ApiLesson, status: LessonStatus): Lesson {
  return {
    id: String(l.id),
    title: l.title,
    type: toUiType[l.type] ?? "reading",
    status,
    durationMin: l.durationMinutes ?? undefined,
    optional: !l.required,
    description: l.description ?? undefined,
    body: l.contentText ?? undefined,
    url: l.resourceUrl ?? undefined,
  };
}

// ---------- progress ----------

/** Returns my progress in the whole course after the change. */
export const markLessonComplete = (lessonId: string, completed: boolean) =>
  apiFetch<CourseProgressResponse>(`/lessons/${lessonId}/progress`, {
    method: "PUT",
    body: { status: completed ? "COMPLETED" : "NOT_STARTED" },
  });

// ---------- trainer editing ----------
// The updates (PUT) replace every field: anything left out is cleared on the server.

export const createModule = (courseId: string, req: ModuleSaveRequest) =>
  apiFetch<ApiModule>(`/courses/${courseId}/modules`, { method: "POST", body: req });

export const updateModule = (moduleId: number, req: ModuleSaveRequest) =>
  apiFetch<ApiModule>(`/modules/${moduleId}`, { method: "PUT", body: req });

export const createLesson = (moduleId: number, req: LessonSaveRequest) =>
  apiFetch<ApiLesson>(`/modules/${moduleId}/lessons`, { method: "POST", body: req });

export const updateLesson = (lessonId: number, req: LessonSaveRequest) =>
  apiFetch<ApiLesson>(`/lessons/${lessonId}`, { method: "PUT", body: req });

export const reorderModules = (courseId: string, ids: number[]) =>
  apiFetch<ApiModule[]>(`/courses/${courseId}/modules/order`, { method: "PUT", body: { ids } });

export const reorderLessons = (moduleId: number, ids: number[]) =>
  apiFetch<ApiLesson[]>(`/modules/${moduleId}/lessons/order`, { method: "PUT", body: { ids } });

export const deleteLesson = (lessonId: number) => apiFetch<void>(`/lessons/${lessonId}`, { method: "DELETE" });

export const deleteModule = (moduleId: number) => apiFetch<void>(`/modules/${moduleId}`, { method: "DELETE" });

// ---------- Save everything the trainer changed in the content editor ----------

const isServerId = (id: string) => /^\d+$/.test(id);

/**
 * Compares the editor's drafts with the course as it was loaded, and sends only the changes:
 * deleted lessons, new/renamed modules, new/edited lessons, then the new order.
 */
export async function saveCourseContent(courseId: string, original: Course, drafts: ModuleDraft[]) {
  const originalLessons = new Map(
    original.modules.flatMap((m) => m.lessons.filter((l) => l.type !== "assessment").map((l) => [l.id, { lesson: l, moduleId: m.id }] as const)),
  );
  const keptLessonIds = new Set(drafts.flatMap((m) => m.lessons.map((l) => l.id)));

  // 1. lessons that were removed
  for (const id of originalLessons.keys()) {
    if (!keptLessonIds.has(id)) await deleteLesson(Number(id));
  }

  // 2. modules (new ones get a server id) and their lessons
  const moduleIds: number[] = [];
  for (const draft of drafts) {
    const before = original.modules.find((m) => m.id === draft.id);
    let moduleId: number;
    if (!isServerId(draft.id)) {
      moduleId = (await createModule(courseId, { title: draft.title.trim() || "New module" })).id;
    } else {
      moduleId = Number(draft.id);
      if (before && before.title !== draft.title) {
        await updateModule(moduleId, { title: draft.title.trim(), description: before.description });
      }
    }
    moduleIds.push(moduleId);

    const lessonIds: number[] = [];
    for (const l of draft.lessons) {
      const old = originalLessons.get(l.id)?.lesson;
      const isReading = l.type === "reading";
      const req: LessonSaveRequest = {
        title: l.title.trim(),
        description: old?.description,
        type: toApiType[l.type] ?? "TEXT",
        resourceUrl: isReading ? undefined : l.url.trim() || undefined,
        // Other lesson types can carry text too; the editor doesn't show it, so keep what was there
        contentText: isReading ? l.body : old?.type === l.type ? old.body : undefined,
        durationMinutes: l.durationMin ? Number(l.durationMin) : undefined,
        required: !l.optional,
      };
      const unchanged =
        old &&
        old.title === l.title &&
        old.type === l.type &&
        (old.url ?? "") === l.url &&
        (old.body ?? "") === l.body &&
        String(old.durationMin ?? "") === l.durationMin &&
        !!old.optional === l.optional;
      if (unchanged) lessonIds.push(Number(l.id));
      else lessonIds.push((await (old ? updateLesson(Number(l.id), req) : createLesson(moduleId, req))).id);
    }
    if (lessonIds.length > 1) await reorderLessons(moduleId, lessonIds);
  }

  // 3. module order
  if (moduleIds.length > 1) await reorderModules(courseId, moduleIds);
}
