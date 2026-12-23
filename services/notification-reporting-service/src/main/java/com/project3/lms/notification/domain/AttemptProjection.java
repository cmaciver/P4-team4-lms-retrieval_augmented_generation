package com.project3.lms.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "attempt_projection")
public class AttemptProjection {

    @Id
    @Column(name = "attempt_id", length = 64)
    private String attemptId;

    @Column(name = "learner_id", nullable = false, length = 64)
    private String learnerId;

    @Column(name = "course_id", length = 64)
    private String courseId;

    @Column(nullable = false)
    private boolean passed;
}
