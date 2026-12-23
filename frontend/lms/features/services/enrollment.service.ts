import { apiFetch } from "./api.client";
import { fetchRawContent } from "./content.service";
import { fetchCourseDetail } from "./course.service";
import type { CourseLearner, EnrollmentStatus, EnrollmentSummary, PageResponse } from "@/features/types/api.types";
import { sleep } from "@/features/utils/wait";

// M4 - Enrollment.

export const enroll = (courseId: string | number) =>
  apiFetch<{ enrollmentId: number; status: EnrollmentStatus }>(`/courses/${courseId}/enrollments`, { method: "POST" });

const fetchEnrollment = (enrollmentId: number) =>
  apiFetch<{ enrollmentId: number; status: EnrollmentStatus | "PENDING" }>(`/enrollments/${enrollmentId}`);

/**
 * enroll() only starts an enrollment. The catalog then approves it, and the other services hear about it.
 * Resolves "ready" once the lessons are unlocked, "rejected" if it was refused, or "pending" if it's
 * still going after timeoutMs.
 */
export async function waitForEnrollment(
  courseId: string | number,
  enrollmentId: number,
  timeoutMs = 30_000,
  everyMs = 1_000,
): Promise<"ready" | "rejected" | "pending"> {
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    try {
      const { status } = await fetchEnrollment(enrollmentId);
      if (status === "REJECTED") return "rejected";
      if (status !== "PENDING") {
        const [detail, outline] = await Promise.all([fetchCourseDetail(courseId), fetchRawContent(courseId)]);
        if (detail.viewer.enrollmentId && outline.enrolled) return "ready";
      }
    } catch {
      // The enrollment itself went through; a failed check just means asking again
    }
    if (Date.now() >= deadline) return "pending";
    await sleep(everyMs);
  }
}

// What the enrollment API itself knows; the rest of EnrollmentSummary belongs to other services
type RawEnrollment = Omit<EnrollmentSummary, "status" | "category" | "trainerName" | "reviewId"> & {
  status: EnrollmentStatus | "PENDING";
};

export async function fetchMyEnrollments(status?: EnrollmentStatus): Promise<PageResponse<EnrollmentSummary>> {
  const page = await apiFetch<PageResponse<RawEnrollment>>("/enrollments", { query: { status, size: 100 } });
  const content = await Promise.all(
    page.content.map(async (e): Promise<EnrollmentSummary[]> => {
      if (e.status === "PENDING") return []; // not approved yet; waitForEnrollment() covers the few seconds it takes
      const course = e.status === "REJECTED" ? null : await fetchCourseDetail(e.courseId).catch(() => null);
      return [
        {
          ...e,
          status: e.status,
          category: course?.category ?? null,
          trainerName: course?.trainerName ?? "your trainer",
          progressPercent: e.progressPercent,
          reviewId: course?.viewer.reviewId ?? null,
        },
      ];
    }),
  );
  return { ...page, content: content.flat() };
}

export const fetchCourseLearners = (courseId: string | number) =>
  apiFetch<CourseLearner[]>(`/courses/${courseId}/enrollments`);
