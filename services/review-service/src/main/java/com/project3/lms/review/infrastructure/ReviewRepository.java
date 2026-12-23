package com.project3.lms.review.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.project3.lms.review.domain.ModerationStatus;
import com.project3.lms.review.domain.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    record RatingCount(int rating, long reviews) {
    }

    Optional<Review> findByIdAndDeletedAtIsNull(long id);

    boolean existsByEnrollmentIdAndDeletedAtIsNull(long enrollmentId);

    Page<Review> findByStatusInAndDeletedAtIsNull(Collection<ModerationStatus> statuses, Pageable page);

    /** Approved reviews plus the reader's own. */
    @Query("""
            select r from Review r
            where r.courseId = :courseId and r.deletedAt is null and (r.status = APPROVED or r.learnerId = :readerId)""")
    Page<Review> findVisible(long courseId, UUID readerId, Pageable page);

    @Query("""
            select new com.project3.lms.review.infrastructure.ReviewRepository$RatingCount(r.rating, count(r)) from Review r
            where r.courseId = :courseId and r.deletedAt is null and r.status = APPROVED
            group by r.rating""")
    List<RatingCount> countByRating(long courseId);

    // one review change per course
    @Query(value = "select enrollment_id from eligibility_projection where course_id = :courseId for update", nativeQuery = true)
    List<Long> lockCourse(long courseId);
}
