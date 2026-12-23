package com.project3.lms.notification.application;

import com.project3.lms.notification.api.dto.ReportSummary;
import com.project3.lms.notification.domain.CourseProjection;
import com.project3.lms.notification.infrastructure.persistence.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock UserProjectionRepository users;
    @Mock CourseProjectionRepository courses;
    @Mock EnrolmentProjectionRepository enrolments;
    @Mock ReviewProjectionRepository reviews;
    @Mock AttemptProjectionRepository attempts;

    ReportService service;

    @BeforeEach
    void setUp() {
        service = new ReportService(users, courses, enrolments, reviews, attempts);
    }

    private static CourseProjection course(String id, String title) {
        CourseProjection c = new CourseProjection();
        c.setCourseId(id);
        c.setTitle(title);
        c.setStatus("PUBLISHED");
        return c;
    }

    @Test
    void summaryCombinesTheReadModel() {
        when(users.count()).thenReturn(5L);
        when(users.countByRole("ADMIN")).thenReturn(1L);
        when(users.countByRole("TRAINER")).thenReturn(1L);
        when(users.countByRole("LEARNER")).thenReturn(3L);
        when(courses.countByStatus("PUBLISHED")).thenReturn(3L);
        when(enrolments.countByStatus("CONFIRMED")).thenReturn(3L);
        when(enrolments.countByStatus("COMPLETED")).thenReturn(1L);
        when(enrolments.averageCompletionPercent(any())).thenReturn(62.4);
        when(attempts.count()).thenReturn(4L);
        when(attempts.countByPassedTrue()).thenReturn(3L);
        when(reviews.averageRating("APPROVED")).thenReturn(4.26);
        when(reviews.countByModerationStatus("PENDING")).thenReturn(2L);
        when(courses.findByStatus("PUBLISHED")).thenReturn(List.of(course("c1", "Alpha"), course("c2", "Beta"), course("c3", "Gamma")));
        when(enrolments.enrolmentCountsByCourse(any())).thenReturn(List.<Object[]>of(new Object[]{"c1", 1L}, new Object[]{"c2", 3L}));
        when(reviews.ratingStatsByCourse("APPROVED")).thenReturn(Collections.singletonList(new Object[]{"c2", 4.25, 2L}));

        ReportSummary summary = service.summary();

        assertThat(summary.totalUsers()).isEqualTo(5);
        assertThat(summary.usersByRole()).containsExactly(
                java.util.Map.entry("ADMIN", 1L), java.util.Map.entry("TRAINER", 1L), java.util.Map.entry("LEARNER", 3L));
        assertThat(summary.totalPublishedCourses()).isEqualTo(3);
        assertThat(summary.totalEnrollments()).isEqualTo(4);
        assertThat(summary.activeEnrollments()).isEqualTo(3);
        assertThat(summary.completedEnrollments()).isEqualTo(1);
        assertThat(summary.averageCompletionPercent()).isEqualTo(62);
        assertThat(summary.averageCourseRating()).isEqualTo(4.3);
        assertThat(summary.pendingModerationCount()).isEqualTo(2);
        assertThat(summary.totalAttempts()).isEqualTo(4);
        assertThat(summary.assessmentPassRate()).isEqualTo(75);

        // most enrolled first; ties broken by title
        assertThat(summary.topCourses()).extracting(ReportSummary.CourseStat::courseId).containsExactly("c2", "c1", "c3");
        ReportSummary.CourseStat top = summary.topCourses().get(0);
        assertThat(top.enrollments()).isEqualTo(3);
        assertThat(top.averageRating()).isEqualTo(4.3);
        assertThat(top.reviewCount()).isEqualTo(2);
        assertThat(summary.topCourses().get(1).averageRating()).isNull();
        assertThat(summary.topCourses().get(1).reviewCount()).isZero();
    }

    @Test
    void summaryOnAnEmptySystemIsAllZeros() {
        when(enrolments.averageCompletionPercent(any())).thenReturn(null);
        when(reviews.averageRating("APPROVED")).thenReturn(null);

        ReportSummary summary = service.summary();

        assertThat(summary.totalUsers()).isZero();
        assertThat(summary.averageCompletionPercent()).isZero();
        assertThat(summary.averageCourseRating()).isNull();
        assertThat(summary.assessmentPassRate()).isZero();
        assertThat(summary.topCourses()).isEmpty();
    }

    @Test
    void topCoursesAreCappedAtFive() {
        when(enrolments.averageCompletionPercent(any())).thenReturn(null);
        when(reviews.averageRating("APPROVED")).thenReturn(null);
        when(courses.findByStatus("PUBLISHED")).thenReturn(List.of(
                course("c1", "A"), course("c2", "B"), course("c3", "C"), course("c4", "D"), course("c5", "E"), course("c6", "F")));

        assertThat(service.summary().topCourses()).hasSize(5);
    }
}
