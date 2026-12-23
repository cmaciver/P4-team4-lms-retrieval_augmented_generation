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
@Table(name = "enrolment_projection")
public class EnrolmentProjection {

    @Id
    @Column(name = "enrolment_id", length = 64)
    private String enrolmentId;

    @Column(name = "learner_id", nullable = false, length = 64)
    private String learnerId;

    @Column(name = "course_id", nullable = false, length = 64)
    private String courseId;

    @Column(nullable = false, length = 20)
    private String status;   // CONFIRMED | COMPLETED | REJECTED

    @Column(name = "completion_percent", nullable = false)
    private int completionPercent;
}
