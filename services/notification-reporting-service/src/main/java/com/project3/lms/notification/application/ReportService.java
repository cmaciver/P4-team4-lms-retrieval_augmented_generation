package com.project3.lms.notification.application;

import com.project3.lms.notification.api.dto.ReportSummary;
import com.project3.lms.notification.domain.CourseProjection;
import com.project3.lms.notification.infrastructure.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M6 - Reporting: numbers for the admin dashboard. In the monolith these were queries across every module's tables.
 * Here they are computed from this service's own read model, which the event consumers keep up to date.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    static final List<String> ROLES = List.of("ADMIN", "TRAINER", "LEARNER");
    static final List<String> LIVE_ENROLMENTS = List.of("CONFIRMED", "COMPLETED");   // i.e. not rejected/cancelled
    static final int TOP_COURSES = 5;

    private final UserProjectionRepository users;
    private final CourseProjectionRepository courses;
    private final EnrolmentProjectionRepository enrolments;
    private final ReviewProjectionRepository reviews;
    private final AttemptProjectionRepository attempts;

    public ReportSummary summary() {
        Map<String, Long> byRole = new LinkedHashMap<>();
        for (String role : ROLES) {
            byRole.put(role, users.countByRole(role));
        }

        long active = enrolments.countByStatus("CONFIRMED");
        long completed = enrolments.countByStatus("COMPLETED");
        Double avgCompletion = enrolments.averageCompletionPercent(LIVE_ENROLMENTS);

        long totalAttempts = attempts.count();
        int passRate = totalAttempts == 0 ? 0
                : (int) Math.round(attempts.countByPassedTrue() * 100.0 / totalAttempts);

        Double avgRating = reviews.averageRating("APPROVED");

        return new ReportSummary(
                users.count(),
                byRole,
                courses.countByStatus("PUBLISHED"),
                active + completed,
                active,
                completed,
                avgCompletion == null ? 0 : (int) Math.round(avgCompletion),
                avgRating == null ? null : roundToOneDecimal(avgRating),
                reviews.countByModerationStatus("PENDING"),
                totalAttempts,
                passRate,
                topCourses());
    }

    private List<ReportSummary.CourseStat> topCourses() {
        Map<String, Long> enrolmentCounts = new HashMap<>();
        for (Object[] row : enrolments.enrolmentCountsByCourse(LIVE_ENROLMENTS)) {
            enrolmentCounts.put((String) row[0], ((Number) row[1]).longValue());
        }
        Map<String, Object[]> ratings = new HashMap<>();
        for (Object[] row : reviews.ratingStatsByCourse("APPROVED")) {
            ratings.put((String) row[0], row);
        }

        return courses.findByStatus("PUBLISHED").stream()
                .map(course -> toStat(course, enrolmentCounts, ratings))
                .sorted(Comparator.comparingLong(ReportSummary.CourseStat::enrollments).reversed()
                        .thenComparing(ReportSummary.CourseStat::title, Comparator.nullsLast(Comparator.<String>naturalOrder())))
                .limit(TOP_COURSES)
                .toList();
    }

    private ReportSummary.CourseStat toStat(CourseProjection course, Map<String, Long> enrolmentCounts, Map<String, Object[]> ratings) {
        Object[] rating = ratings.get(course.getCourseId());
        Double average = rating == null ? null : roundToOneDecimal(((Number) rating[1]).doubleValue());
        long reviewCount = rating == null ? 0 : ((Number) rating[2]).longValue();
        return new ReportSummary.CourseStat(course.getCourseId(), course.getTitle(),
                enrolmentCounts.getOrDefault(course.getCourseId(), 0L), average, reviewCount);
    }

    private static double roundToOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
