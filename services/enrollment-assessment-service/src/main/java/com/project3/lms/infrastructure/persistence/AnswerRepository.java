
package com.project3.lms.infrastructure.persistence;

import com.project3.lms.domain.Answer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnswerRepository extends JpaRepository<Answer, Long> {

    List<Answer> findByQuestion_QuestionId(Long questionId);
}
