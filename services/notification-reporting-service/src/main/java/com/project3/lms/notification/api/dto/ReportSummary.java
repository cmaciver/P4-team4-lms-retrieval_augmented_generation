package com.project3.lms.notification.api.dto;

import java.util.List;
import java.util.Map;

// 200 body of GET /api/v1/admin/reports/summary (admin dashboard metrics)
public record ReportSummary(
        long totalUsers,
        Map<String, Long> usersByRole,
        long totalPublishedCourses,
        long totalEnrollments,            // not cancelled (confirmed + completed)
        long activeEnrollments,           // extra
        long completedEnrollments,        // extra
        int averageCompletionPercent,     // across non-cancelled enrollments
        Double averageCourseRating,       // approved reviews
        long pendingModerationCount,
        long totalAttempts,               // extra
        int assessmentPassRate,           // extra: % of attempts that passed
        List<CourseStat> topCourses       // extra: most enrolled courses
) {
    public record CourseStat(String courseId, String title, long enrollments, Double averageRating, long reviewCount) {}
}
