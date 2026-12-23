package com.project3.lms.application.service;

import com.project3.lms.application.dto.request.AiDraftRequest;
import com.project3.lms.application.dto.request.AssessmentRequest.QuestionRequest;
import com.project3.lms.application.dto.response.AssessmentDetail;
import com.project3.lms.domain.Answer;
import com.project3.lms.domain.Assessment;
import com.project3.lms.domain.AssessmentStatus;
import com.project3.lms.domain.CourseRef;
import com.project3.lms.domain.Question;
import com.project3.lms.infrastructure.ai.LessonText;
import com.project3.lms.infrastructure.ai.LessonTextClient;
import com.project3.lms.infrastructure.ai.QuizDrafter;
import com.project3.lms.infrastructure.persistence.AssessmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class QuizDraftService {

    private final AssessmentService assessmentService;
    private final AssessmentRepository assessmentRepository;
    private final CourseAccess access;
    private final LessonTextClient lessons;
    private final QuizDrafter drafter;

    public QuizDraftService(
            AssessmentService assessmentService,
            AssessmentRepository assessmentRepository,
            CourseAccess access,
            LessonTextClient lessons,
            QuizDrafter drafter
    ) {
        this.assessmentService = assessmentService;
        this.assessmentRepository = assessmentRepository;
        this.access = access;
        this.lessons = lessons;
        this.drafter = drafter;
    }

    public AssessmentDetail draft(Long assessmentId, AiDraftRequest request, String authorization) {
        Assessment assessment = assessmentService.find(assessmentId);
        CourseRef course = access.requireCanEdit(assessment.getCourseId());
        if (assessment.getStatus() != AssessmentStatus.DRAFT) {
            throw new IllegalStateException("AI questions can only be added to a draft assessment.");
        }

        LessonText lesson = lessons.fetch(request.lessonId(), authorization);
        if (!assessment.getCourseId().equals(lesson.courseId())) {
            throw new IllegalArgumentException("That lesson belongs to a different course.");
        }

        List<QuestionRequest> drafted = drafter.draft(lesson.title(), lesson.text(), request.countOrDefault());
        int sequenceNo = assessment.getQuestions().stream()
                .mapToInt(Question::getSequenceNo).max().orElse(0) + 1;
        for (QuestionRequest asked : drafted) {
            Question question = new Question(asked.text(), sequenceNo++);
            question.setSource("AI_DRAFT");
            asked.options().forEach(option -> question.addAnswer(new Answer(option.text(), option.correct())));
            assessment.addQuestion(question);
        }
        return AssessmentService.toDetail(assessmentRepository.saveAndFlush(assessment), course, true, null);
    }
}
