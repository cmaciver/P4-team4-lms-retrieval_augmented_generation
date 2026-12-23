import { apiFetch } from "./api.client";
import type { ModerationStatus, PageResponse, RatingSummary, ReviewDetail, ReviewPublic } from "@/features/types/api.types";

// M5 - Reviews and moderation.

export const fetchCourseReviews = (courseId: string | number) =>
  apiFetch<PageResponse<ReviewPublic>>(`/courses/${courseId}/reviews`, { query: { size: 50 } });

export const fetchRatingSummary = (courseId: string | number) => apiFetch<RatingSummary>(`/courses/${courseId}/rating-summary`);

export const createReview = (enrollmentId: number, rating: number, comment: string) =>
  apiFetch<ReviewDetail>(`/enrollments/${enrollmentId}/reviews`, { method: "POST", body: { rating, comment } });

export const updateReview = (reviewId: number, rating: number, comment: string) =>
  apiFetch<ReviewDetail>(`/reviews/${reviewId}`, { method: "PUT", body: { rating, comment } });

export const deleteReview = (reviewId: number) => apiFetch<void>(`/reviews/${reviewId}`, { method: "DELETE" });

export const fetchModerationQueue = (moderationStatus?: ModerationStatus) =>
  apiFetch<PageResponse<ReviewDetail>>("/admin/reviews", { query: { moderationStatus, size: 100 } });

export const moderateReview = (reviewId: number, decision: "APPROVED" | "REJECTED", reason?: string) =>
  apiFetch<ReviewDetail>(`/admin/reviews/${reviewId}/moderation`, { method: "PATCH", body: { decision, reason } });
