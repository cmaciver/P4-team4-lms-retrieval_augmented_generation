package com.project3.lms.infrastructure.persistence;

import com.project3.lms.domain.Assessment;
import com.project3.lms.domain.AssessmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {

    List<Assessment> findByCourseIdOrderByModuleIdAscSequenceNoAsc(Long courseId);

    List<Assessment> findByCourseIdAndStatusOrderByModuleIdAscSequenceNoAsc(
            Long courseId,
            AssessmentStatus status
    );

    @Query("select coalesce(max(a.sequenceNo), 0) from Assessment a where a.moduleId = :moduleId")
    int maxSequenceNo(Long moduleId);
}
