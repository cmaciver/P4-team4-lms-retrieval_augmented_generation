package com.project3.lms.application.service;

import com.project3.lms.application.dto.request.AssessmentRequest;
import com.project3.lms.application.dto.response.AssessmentDetail;
import com.project3.lms.application.dto.response.AssessmentDetail.OptionDetail;
import com.project3.lms.application.dto.response.AssessmentDetail.QuestionDetail;
import com.project3.lms.application.dto.response.AssessmentSummary;
import com.project3.lms.domain.Answer;
import com.project3.lms.domain.Assessment;
import com.project3.lms.domain.AssessmentStatus;
import com.project3.lms.domain.Attempt;
import com.project3.lms.domain.CourseRef;
import com.project3.lms.domain.Question;
import com.project3.lms.infrastructure.persistence.AssessmentRepository;
import com.project3.lms.infrastructure.persistence.AttemptRepository;
import com.project3.lms.presentation.exception.ResourceNotFoundException;
import com.project3.lms.security.CurrentUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** Building and reading assessments. Scores are percentages. Same rules as P2. */
@Service
@Transactional
public class AssessmentService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final AssessmentRepository assessmentRepository;
    private final AttemptRepository attemptRepository;
    private final CourseAccess access;
    private final CurrentUser currentUser;

    public AssessmentService(
            AssessmentRepository assessmentRepository,
            AttemptRepository attemptRepository,
            CourseAccess access,
            CurrentUser currentUser
    ) {
        this.assessmentRepository = assessmentRepository;
        this.attemptRepository = attemptRepository;
        this.access = access;
        this.currentUser = currentUser;
    }

    /** Creates an assessment, or replaces the one the request names. */
    public AssessmentDetail save(Long courseId, AssessmentRequest request) {
        CourseRef course = access.requireCanEdit(courseId);
        requireOneCorrectOption(request.questions());

        String title = request.title().trim();
        boolean titleTaken = assessmentRepository
                .findByCourseIdOrderByModuleIdAscSequenceNoAsc(courseId).stream()
                .anyMatch(other -> other.getTitle().equalsIgnoreCase(title)
                        && !other.getAssessmentId().equals(request.assessmentId()));
        if (titleTaken) {
            throw new IllegalStateException(
                    "This course already has an assessment called \"" + title + "\"."
            );
        }

        Assessment assessment = request.assessmentId() == null
                ? new Assessment(courseId, request.moduleId(),
                        nextSequenceNo(request.moduleId()), title)
                : emptied(courseId, request);

        String description = request.description();
        assessment.setTitle(title);
        assessment.setDescription(
                description == null || description.isBlank() ? null : description.trim());
        assessment.setPassScore(BigDecimal.valueOf(request.passScore()));
        assessment.setMaxScore(HUNDRED);
        assessment.setStatus(Boolean.FALSE.equals(request.published())
                ? AssessmentStatus.DRAFT : AssessmentStatus.PUBLISHED);

        int sequenceNo = 1;
        for (AssessmentRequest.QuestionRequest asked : request.questions()) {
            Question question = new Question(asked.text().trim(), sequenceNo++);
            asked.options().forEach(option -> question.addAnswer(
                    new Answer(option.text().trim(), option.correct())));
            assessment.addQuestion(question);
        }

        return toDetail(assessmentRepository.saveAndFlush(assessment), course, true, null);
    }

    /** Allowed even after learners have taken it: only the questions are locked then. */
    public void setAttemptLimit(Long assessmentId, Integer maxAttempts) {
        Assessment assessment = find(assessmentId);
        access.requireCanEdit(assessment.getCourseId());
        assessment.setMaxAttempts(maxAttempts);
    }

    /** DRAFT to PUBLISHED or ARCHIVED, and PUBLISHED to ARCHIVED. */
    public AssessmentDetail updateStatus(Long assessmentId, AssessmentStatus newStatus) {
        Assessment assessment = find(assessmentId);
        CourseRef course = access.requireCanEdit(assessment.getCourseId());
        AssessmentStatus current = assessment.getStatus();

        if (current != newStatus) {
            requireNotArchived(assessment);
            if (newStatus == AssessmentStatus.DRAFT) {
                throw new IllegalStateException(
                        "Published assessments cannot be changed back to draft."
                );
            }
            assessment.setStatus(newStatus);
        }
        return toDetail(assessment, course, true, null);
    }

    /** Trainers and admins see all of them; enrolled learners see the published ones. */
    @Transactional(readOnly = true)
    public List<AssessmentSummary> listForCourse(Long courseId) {
        boolean editor = access.canEdit(access.find(courseId));
        if (!editor) {
            access.requireEnrolled(courseId);
        }
        List<Assessment> assessments = editor
                ? assessmentRepository.findByCourseIdOrderByModuleIdAscSequenceNoAsc(courseId)
                : assessmentRepository.findByCourseIdAndStatusOrderByModuleIdAscSequenceNoAsc(
                        courseId, AssessmentStatus.PUBLISHED);
        return assessments.stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public AssessmentDetail get(Long assessmentId) {
        Assessment assessment = find(assessmentId);
        CourseRef course = access.find(assessment.getCourseId());
        boolean editor = access.canEdit(course);
        if (!editor) {
            access.requireEnrolled(course.getCourseId());
            if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
                throw new AccessDeniedException("This assessment isn't available yet.");
            }
        }
        long used = attemptRepository.countByAssessment_AssessmentIdAndUserId(
                assessmentId, currentUser.id());
        return toDetail(assessment, course, editor, attemptsLeft(assessment, used));
    }

    Assessment find(Long assessmentId) {
        return assessmentRepository.findById(assessmentId)
                // Rows from before V8 have no course, so nobody could be allowed to see them
                .filter(assessment -> assessment.getCourseId() != null)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment " + assessmentId + " not found."
                ));
    }

    /** Null means no limit. Never negative. */
    static Integer attemptsLeft(Assessment assessment, long used) {
        Integer max = assessment.getMaxAttempts();
        return max == null ? null : (int) Math.max(0, max - used);
    }

    /** An existing assessment with its questions removed, ready for the new ones. */
    private Assessment emptied(Long courseId, AssessmentRequest request) {
        Assessment assessment = assessmentRepository.findById(request.assessmentId())
                .filter(found -> courseId.equals(found.getCourseId()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment " + request.assessmentId() + " not found in this course."
                ));
        requireNotArchived(assessment);
        if (attemptRepository.existsByAssessment_AssessmentId(assessment.getAssessmentId())) {
            throw new IllegalStateException(
                    "Learners have already taken this assessment, so its questions can't change."
            );
        }
        if (!assessment.getModuleId().equals(request.moduleId())) {
            assessment.setSequenceNo(nextSequenceNo(request.moduleId()));
            assessment.setModuleId(request.moduleId());
        }
        assessment.setQuestions(List.of());
        // Delete the old questions before inserting new ones: sequence_no is unique
        assessmentRepository.flush();
        return assessment;
    }

    private int nextSequenceNo(Long moduleId) {
        return assessmentRepository.maxSequenceNo(moduleId) + 1;
    }

    private static void requireNotArchived(Assessment assessment) {
        if (assessment.getStatus() == AssessmentStatus.ARCHIVED) {
            throw new IllegalStateException(
                    "Archived assessments cannot be reopened or modified."
            );
        }
    }

    private static void requireOneCorrectOption(
            List<AssessmentRequest.QuestionRequest> questions
    ) {
        for (int i = 0; i < questions.size(); i++) {
            long correct = questions.get(i).options().stream()
                    .filter(AssessmentRequest.OptionRequest::correct).count();
            if (correct != 1) {
                throw new IllegalArgumentException(
                        "Question " + (i + 1) + " must have exactly one correct option."
                );
            }
        }
    }

    private AssessmentSummary toSummary(Assessment assessment) {
        List<Attempt> mine = attemptRepository
                .findByAssessment_AssessmentIdAndUserIdOrderByAttemptIdDesc(
                        assessment.getAssessmentId(), currentUser.id());
        BigDecimal best = mine.stream().map(Attempt::getScore)
                .filter(Objects::nonNull).max(BigDecimal::compareTo).orElse(null);
        return new AssessmentSummary(
                assessment.getAssessmentId(),
                assessment.getTitle(),
                assessment.getDescription(),
                assessment.getModuleId(),
                assessment.getPassScore(),
                assessment.getQuestions().size(),
                assessment.getStatus(),
                mine.size(),
                best,
                mine.stream().anyMatch(Attempt::getPassed),
                assessment.getMaxAttempts(),
                attemptsLeft(assessment, mine.size())
        );
    }

    static AssessmentDetail toDetail(
            Assessment assessment,
            CourseRef course,
            boolean showAnswers,
            Integer attemptsLeft
    ) {
        List<QuestionDetail> questions = assessment.getQuestions().stream()
                .map(question -> new QuestionDetail(
                        question.getQuestionId(),
                        question.getBody(),
                        question.getSequenceNo(),
                        options(question, showAnswers),
                        question.getSource()))
                .toList();
        return new AssessmentDetail(
                assessment.getAssessmentId(),
                course.getCourseId(),
                course.getTitle(),
                assessment.getModuleId(),
                assessment.getTitle(),
                assessment.getDescription(),
                assessment.getPassScore(),
                assessment.getStatus(),
                assessment.getMaxAttempts(),
                attemptsLeft,
                questions
        );
    }

    static List<OptionDetail> options(Question question, boolean showAnswers) {
        return question.getAnswers().stream()
                .map(answer -> new OptionDetail(
                        answer.getAnswerId(),
                        answer.getBody(),
                        showAnswers ? Boolean.TRUE.equals(answer.getCorrect()) : null))
                .toList();
    }
}
