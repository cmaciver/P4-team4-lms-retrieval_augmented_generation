package com.project3.lms.application.service;

import com.project3.lms.application.dto.request.AttemptRequest;
import com.project3.lms.application.dto.response.AttemptDetail;
import com.project3.lms.application.dto.response.AttemptDetail.QuestionResult;
import com.project3.lms.application.dto.response.AttemptResult;
import com.project3.lms.application.dto.response.AttemptSummary;
import com.project3.lms.domain.Answer;
import com.project3.lms.domain.Assessment;
import com.project3.lms.domain.AssessmentStatus;
import com.project3.lms.domain.Attempt;
import com.project3.lms.domain.AttemptAnswer;
import com.project3.lms.domain.CourseRef;
import com.project3.lms.domain.Question;
import com.project3.lms.domain.UserRef;
import com.project3.lms.infrastructure.messaging.kafka.event.AssessmentGradedPayload;
import com.project3.lms.infrastructure.messaging.kafka.outbox.OutboxService;
import com.project3.lms.infrastructure.persistence.AttemptRepository;
import com.project3.lms.infrastructure.persistence.UserRefRepository;
import com.project3.lms.presentation.exception.ResourceNotFoundException;
import com.project3.lms.security.CurrentUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Taking assessments and reviewing attempts. Same rules as P2. */
@Service
@Transactional
public class AttemptService {

    private static final String ASSESSMENT_TOPIC = "assessment.events";

    private final AttemptRepository attemptRepository;
    private final AssessmentService assessments;
    private final CourseAccess access;
    private final CourseCompletionService completion;
    private final CurrentUser currentUser;
    private final UserRefRepository users;
    private final OutboxService outboxService;

    public AttemptService(
            AttemptRepository attemptRepository,
            AssessmentService assessments,
            CourseAccess access,
            CourseCompletionService completion,
            CurrentUser currentUser,
            UserRefRepository users,
            OutboxService outboxService
    ) {
        this.attemptRepository = attemptRepository;
        this.assessments = assessments;
        this.access = access;
        this.completion = completion;
        this.currentUser = currentUser;
        this.users = users;
        this.outboxService = outboxService;
    }

    public AttemptResult submit(Long assessmentId, AttemptRequest request) {
        Assessment assessment = assessments.find(assessmentId);
        Long courseId = assessment.getCourseId();
        UUID learnerId = access.requireEnrolled(courseId);

        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            throw new AccessDeniedException("This assessment isn't open for attempts.");
        }

        long used = attemptRepository
                .countByAssessment_AssessmentIdAndUserId(assessmentId, learnerId);
        Integer left = AssessmentService.attemptsLeft(assessment, used);
        if (left != null && left == 0) {
            throw new IllegalStateException("You've used all "
                    + assessment.getMaxAttempts() + " attempts for this assessment.");
        }

        List<Question> questions = assessment.getQuestions();
        Map<Long, Long> picked = pickedOptions(questions, request.answers());

        Attempt attempt = new Attempt(assessment, learnerId);
        int correct = 0;
        for (Question question : questions) {
            Long optionId = picked.get(question.getQuestionId());
            Answer option = question.getAnswers().stream()
                    .filter(answer -> answer.getAnswerId().equals(optionId))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Option " + optionId
                            + " doesn't belong to question " + question.getQuestionId() + "."));
            boolean right = Boolean.TRUE.equals(option.getCorrect());
            if (right) {
                correct++;
            }
            attempt.addAttemptAnswer(new AttemptAnswer(question, option, right));
        }

        BigDecimal score = BigDecimal.valueOf(correct * 100.0 / questions.size())
                .setScale(2, RoundingMode.HALF_UP);
        attempt.setScore(score);
        attempt.setPassed(score.compareTo(assessment.getPassScore()) >= 0);
        attempt.setSubmittedAt(Utc.now());
        attempt.setEvaluatedAt(attempt.getSubmittedAt());
        attempt = attemptRepository.saveAndFlush(attempt);

        publishGraded(attempt, courseId);
        boolean courseCompleted = completion.checkAndComplete(learnerId, courseId);

        return new AttemptResult(
                attempt.getAttemptId(),
                assessmentId,
                score,
                attempt.getPassed(),
                assessment.getPassScore(),
                correct,
                questions.size(),
                Utc.instant(attempt.getSubmittedAt()),
                courseCompleted
        );
    }

    /** Learners get their own. The course's trainer and admins get everyone's, or one learner's. */
    @Transactional(readOnly = true)
    public List<AttemptSummary> history(Long assessmentId, UUID learnerId) {
        Assessment assessment = assessments.find(assessmentId);
        boolean editor = access.canEdit(access.find(assessment.getCourseId()));
        UUID me = currentUser.id();

        if (!editor && learnerId != null && !learnerId.equals(me)) {
            throw new AccessDeniedException("You can only see your own attempts.");
        }
        List<Attempt> attempts = editor && learnerId == null
                ? attemptRepository.findByAssessment_AssessmentIdOrderByAttemptIdDesc(assessmentId)
                : attemptRepository.findByAssessment_AssessmentIdAndUserIdOrderByAttemptIdDesc(
                        assessmentId, learnerId == null ? me : learnerId);

        // Highest score; the earliest one if there's a tie
        Long bestId = attempts.stream()
                .filter(attempt -> attempt.getScore() != null)
                .max(Comparator.comparing(Attempt::getScore)
                        .thenComparing(Attempt::getAttemptId, Comparator.reverseOrder()))
                .map(Attempt::getAttemptId).orElse(null);

        return attempts.stream().map(attempt -> new AttemptSummary(
                attempt.getAttemptId(),
                assessmentId,
                assessment.getTitle(),
                attempt.getScore(),
                attempt.getPassed(),
                Utc.instant(attempt.getSubmittedAt()),
                attempt.getAttemptId().equals(bestId)
        )).toList();
    }

    @Transactional(readOnly = true)
    public AttemptDetail get(Long attemptId) {
        Attempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Attempt " + attemptId + " not found."
                ));
        Assessment assessment = assessments.find(attempt.getAssessment().getAssessmentId());
        CourseRef course = access.find(assessment.getCourseId());
        if (!attempt.getUserId().equals(currentUser.id()) && !access.canEdit(course)) {
            throw new AccessDeniedException("That attempt belongs to someone else.");
        }

        Map<Long, AttemptAnswer> answers = attempt.getAttemptAnswers().stream()
                .collect(Collectors.toMap(
                        answer -> answer.getQuestion().getQuestionId(), Function.identity()));
        List<QuestionResult> results = assessment.getQuestions().stream()
                .map(question -> toResult(question, answers.get(question.getQuestionId())))
                .toList();

        return new AttemptDetail(
                attemptId,
                assessment.getAssessmentId(),
                assessment.getTitle(),
                course.getCourseId(),
                course.getTitle(),
                attempt.getUserId(),
                users.findById(attempt.getUserId()).map(UserRef::getFullName).orElse("Learner"),
                attempt.getScore(),
                attempt.getPassed(),
                assessment.getPassScore(),
                (int) results.stream().filter(QuestionResult::correct).count(),
                results.size(),
                Utc.instant(attempt.getSubmittedAt()),
                results
        );
    }

    private static QuestionResult toResult(Question question, AttemptAnswer answer) {
        Long correctId = question.getAnswers().stream()
                .filter(option -> Boolean.TRUE.equals(option.getCorrect()))
                .map(Answer::getAnswerId).findFirst().orElse(null);
        return new QuestionResult(
                question.getQuestionId(),
                question.getBody(),
                answer == null || answer.getAnswer() == null
                        ? null : answer.getAnswer().getAnswerId(),
                correctId,
                answer != null && answer.getCorrect(),
                AssessmentService.options(question, true)
        );
    }

    private static Map<Long, Long> pickedOptions(
            List<Question> questions,
            List<AttemptRequest.SelectedOption> answers
    ) {
        List<Long> questionIds = questions.stream().map(Question::getQuestionId).toList();
        Map<Long, Long> picked = new HashMap<>();
        for (AttemptRequest.SelectedOption answer : answers) {
            if (!questionIds.contains(answer.questionId())) {
                throw new IllegalArgumentException("Question " + answer.questionId()
                        + " is not part of this assessment.");
            }
            if (picked.put(answer.questionId(), answer.selectedOptionId()) != null) {
                throw new IllegalArgumentException("Question " + answer.questionId()
                        + " was answered twice.");
            }
        }
        if (picked.size() != questions.size()) {
            throw new IllegalArgumentException("Answer every question before submitting ("
                    + picked.size() + " of " + questions.size() + " answered).");
        }
        return picked;
    }

    private void publishGraded(Attempt attempt, Long courseId) {
        outboxService.saveEvent(
                "ATTEMPT",
                attempt.getAttemptId().toString(),
                "AssessmentGraded",
                ASSESSMENT_TOPIC,
                attempt.getUserId().toString(),
                null,
                new AssessmentGradedPayload(
                        attempt.getAttemptId(),
                        attempt.getAssessment().getAssessmentId(),
                        attempt.getAssessment().getTitle(),
                        attempt.getUserId(),
                        courseId,
                        attempt.getScore().stripTrailingZeros().toPlainString() + "%",
                        attempt.getPassed()
                )
        );
    }
}
