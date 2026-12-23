package com.project3.lms.notification.infrastructure.persistence;

import com.project3.lms.notification.domain.ReviewProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewProjectionRepository extends JpaRepository<ReviewProjection, String> {

    long countByModerationStatus(String moderationStatus);

    @Query("select avg(r.rating) from ReviewProjection r where r.moderationStatus = :status")
    Double averageRating(@Param("status") String status);

    /** Rows of [courseId, averageRating, reviewCount]. */
    @Query("select r.courseId, avg(r.rating), count(r) from ReviewProjection r where r.moderationStatus = :status group by r.courseId")
    List<Object[]> ratingStatsByCourse(@Param("status") String status);
}
