package com.project3.lms.notification.infrastructure.persistence;

import com.project3.lms.notification.domain.EnrolmentProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface EnrolmentProjectionRepository extends JpaRepository<EnrolmentProjection, String> {

    long countByStatus(String status);

    List<EnrolmentProjection> findByCourseIdAndStatus(String courseId, String status);

    List<EnrolmentProjection> findByLearnerIdAndCourseIdAndStatus(String learnerId, String courseId, String status);

    @Query("select avg(e.completionPercent) from EnrolmentProjection e where e.status in :statuses")
    Double averageCompletionPercent(@Param("statuses") Collection<String> statuses);

    /** Rows of [courseId, enrolmentCount]. */
    @Query("select e.courseId, count(e) from EnrolmentProjection e where e.status in :statuses group by e.courseId")
    List<Object[]> enrolmentCountsByCourse(@Param("statuses") Collection<String> statuses);
}
