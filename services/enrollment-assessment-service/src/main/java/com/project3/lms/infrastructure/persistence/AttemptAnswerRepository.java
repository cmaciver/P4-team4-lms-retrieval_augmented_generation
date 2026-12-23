
package com.project3.lms.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project3.lms.domain.AttemptAnswer;

public interface AttemptAnswerRepository
        extends JpaRepository<AttemptAnswer, Long> {

    List<AttemptAnswer> findByAttempt_AttemptId(Long attemptId);

    Optional<AttemptAnswer> findByAttempt_AttemptIdAndQuestion_QuestionId(
            Long attemptId,
            Long questionId
    );
}
