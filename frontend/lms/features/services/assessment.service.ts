import { apiFetch } from "./api.client";
import type {
  AssessmentDetail,
  AssessmentSaveRequest,
  AssessmentSummary,
  AttemptDetail,
  AttemptResult,
  AttemptSummary,
  CourseOutlineResponse,
} from "@/features/types/api.types";

// M4 - Assessments and attempts.

// The API knows each assessment's moduleId but not its title; content-service owns modules, so we add it here.

type WithoutModuleTitle<T> = Omit<T, "moduleTitle">;

/** The course's assessments without module titles. */
export const fetchRawAssessments = (courseId: string | number) =>
  apiFetch<WithoutModuleTitle<AssessmentSummary>[]>(`/courses/${courseId}/assessments`);

async function moduleTitles(courseId: string | number): Promise<(moduleId: number) => string> {
  const outline = await apiFetch<CourseOutlineResponse>(`/courses/${courseId}/modules`).catch(() => null);
  const titles = new Map(outline?.modules.map((m) => [m.id, m.title]));
  return (moduleId) => titles.get(moduleId) ?? "Course quiz";
}

export async function fetchCourseAssessments(courseId: string | number): Promise<AssessmentSummary[]> {
  const [assessments, titleOf] = await Promise.all([fetchRawAssessments(courseId), moduleTitles(courseId)]);
  return assessments.map((a) => ({ ...a, moduleTitle: titleOf(a.moduleId) }));
}

/** Finishing the lessons only completes the course once every published assessment is passed too. */
export const hasPassedEveryAssessment = async (courseId: string | number) =>
  (await fetchRawAssessments(courseId)).every((a) => a.passed || a.status !== "PUBLISHED");

export async function fetchAssessment(assessmentId: string | number): Promise<AssessmentDetail> {
  const assessment = await apiFetch<WithoutModuleTitle<AssessmentDetail>>(`/assessments/${assessmentId}`);
  const titleOf = await moduleTitles(assessment.courseId);
  return { ...assessment, moduleTitle: titleOf(assessment.moduleId) };
}

export const saveAssessment = (courseId: string | number, req: AssessmentSaveRequest) =>
  apiFetch<WithoutModuleTitle<AssessmentDetail>>(`/courses/${courseId}/assessments`, { method: "POST", body: req });

export const submitAttempt = (assessmentId: string | number, answers: { questionId: number; selectedOptionId: number }[]) =>
  apiFetch<AttemptResult>(`/assessments/${assessmentId}/attempts`, { method: "POST", body: { answers } });

// Trainer/admin: how many attempts each learner gets. null = unlimited.
export const setAttemptLimit = (assessmentId: string | number, maxAttempts: number | null) =>
  apiFetch<void>(`/assessments/${assessmentId}/attempt-limit`, { method: "PATCH", body: { maxAttempts } });

export const draftQuestions = (assessmentId: string | number, lessonId: number, count: number) =>
  apiFetch<AssessmentDetail>(`/assessments/${assessmentId}/questions/ai-draft`, { method: "POST", body: { lessonId, count } });

export const fetchAttempts = (assessmentId: string | number) => apiFetch<AttemptSummary[]>(`/assessments/${assessmentId}/attempts`);

export const fetchAttempt = (attemptId: string | number) => apiFetch<AttemptDetail>(`/attempts/${attemptId}`);
