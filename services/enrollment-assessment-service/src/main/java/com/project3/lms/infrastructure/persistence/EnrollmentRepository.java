
package com.project3.lms.infrastructure.persistence;

import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import com.project3.lms.domain.EnrollmentStatus;
import java.util.Collection;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import java.util.UUID;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project3.lms.domain.Enrollment;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    Page<Enrollment> findByUserId(UUID userId, Pageable pageable);

    Page<Enrollment> findByUserIdAndStatus(
            UUID userId,
            EnrollmentStatus status,
            Pageable pageable
    );

    List<Enrollment> findByCourseIdAndStatusInOrderByEnrollmentIdDesc(
            Long courseId,
            Collection<EnrollmentStatus> statuses
    );

    Optional<Enrollment> findByUserIdAndCourseId(UUID userId, Long courseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Enrollment e where e.userId = :userId and e.courseId = :courseId")
    Optional<Enrollment> lockByUserIdAndCourseId(@Param("userId") UUID userId, @Param("courseId") Long courseId);
    Optional<Enrollment> findByEnrollmentIdAndUserId(Long enrollmentId, UUID userId);


    @Query(value = "select * from enrollments where status = 'PENDING' and enrolled_at < now() - interval :seconds second",
            nativeQuery = true)
    List<Enrollment> findPendingOlderThan(@Param("seconds") int seconds);

    @Modifying
    @Query("update Enrollment e set e.status = :to where e.enrollmentId = :id and e.status = :from")
    int moveStatus(@Param("id") Long enrollmentId, @Param("from") EnrollmentStatus from, @Param("to") EnrollmentStatus to);
}
