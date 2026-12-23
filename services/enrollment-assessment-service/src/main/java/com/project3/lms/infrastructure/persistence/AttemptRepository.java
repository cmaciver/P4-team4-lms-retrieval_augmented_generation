package com.project3.lms.infrastructure.persistence;

import com.project3.lms.domain.Attempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AttemptRepository extends JpaRepository<Attempt, Long> {

    List<Attempt> findByAssessment_AssessmentIdOrderByAttemptIdDesc(Long assessmentId);

    List<Attempt> findByAssessment_AssessmentIdAndUserIdOrderByAttemptIdDesc(
            Long assessmentId,
            UUID userId
    );

    boolean existsByAssessment_AssessmentId(Long assessmentId);

    long countByAssessment_AssessmentIdAndUserId(Long assessmentId, UUID userId);

    @Query("""
            select count(distinct t.assessment.assessmentId) from Attempt t
            where t.userId = :userId and t.passed = true
              and t.assessment.assessmentId in :assessmentIds""")
    long countPassed(UUID userId, Collection<Long> assessmentIds);
}
