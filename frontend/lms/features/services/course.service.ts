import { apiFetch } from "./api.client";
import type { CourseDetail, CourseRequest, CourseStatus, CourseSummary, PageResponse } from "@/features/types/api.types";

// M2 - Courses: catalogue, details and the DRAFT -> PUBLISHED -> ARCHIVED lifecycle.

export const searchCourses = (query: { q?: string; category?: string; page?: number; size?: number; sort?: string } = {}) =>
  apiFetch<PageResponse<CourseSummary>>("/courses", { query: { size: 50, ...query } });

export const fetchCategories = () => apiFetch<string[]>("/courses/categories");

export const fetchMyCourses = () => apiFetch<PageResponse<CourseSummary>>("/courses/mine", { query: { size: 100 } });

export const fetchAllCourses = (status?: CourseStatus) =>
  apiFetch<PageResponse<CourseSummary>>("/admin/courses", { query: { status, size: 100 } });

export const fetchCourseDetail = (courseId: string | number) => apiFetch<CourseDetail>(`/courses/${courseId}`);

export const createCourse = (req: CourseRequest) => apiFetch<CourseDetail>("/courses", { method: "POST", body: req });

export const updateCourse = (courseId: string | number, req: Partial<CourseRequest>) =>
  apiFetch<CourseDetail>(`/courses/${courseId}`, { method: "PUT", body: req });

export const publishCourse = (courseId: string | number) =>
  apiFetch<CourseDetail>(`/courses/${courseId}/publish`, { method: "PATCH" });

export const archiveCourse = (courseId: string | number) =>
  apiFetch<CourseDetail>(`/courses/${courseId}/archive`, { method: "PATCH" });
