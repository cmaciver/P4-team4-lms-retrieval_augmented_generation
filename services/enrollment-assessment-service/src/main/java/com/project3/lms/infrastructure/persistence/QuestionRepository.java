
package com.project3.lms.infrastructure.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project3.lms.domain.Question;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByAssessment_AssessmentIdOrderBySequenceNoAsc(
            Long assessmentId
    );
}
