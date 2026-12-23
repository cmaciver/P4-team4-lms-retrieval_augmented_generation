
package com.project3.lms.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "questions",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_question_assessment_seq",
            columnNames = {"assessment_id", "sequence_no"}
        )
    }
)
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "question_id")
    private Long questionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assessment_id", nullable = false)
    private Assessment assessment;

    @Column(name = "body", nullable = false, length = 500)
    private String body;

    @Column(name = "sequence_no", nullable = false)
    private Integer sequenceNo;

    @Column(name = "source", nullable = false, length = 20)
    private String source = "MANUAL";

    @OneToMany(
        mappedBy = "question",
        cascade = CascadeType.ALL,
        orphanRemoval = true
    )
    @OrderBy("answerId")
    private List<Answer> answers = new ArrayList<>();

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    @Column(name = "updated_by")
    private Long updatedBy;

    public Question() {
    }

    public Question(String body, Integer sequenceNo) {
        this.body = body;
        this.sequenceNo = sequenceNo;
    }

    public void addAnswer(Answer answer) {
        answers.add(answer);
        answer.setQuestion(this);
    }

    public Long getQuestionId() {
        return questionId;
    }

    public void setAssessment(Assessment assessment) {
        this.assessment = assessment;
    }

    public String getBody() {
        return body;
    }

    public Integer getSequenceNo() {
        return sequenceNo;
    }

    public List<Answer> getAnswers() {
        return answers;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
