package com.syskan.lms.content.domain;

import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Primary key of enrolment_ref: one row per (course, learner). */
@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(staticName = "of")
public class EnrolmentRefId implements Serializable {

    @Column(name = "course_id")
    private Long courseId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "learner_id", length = 36)
    private UUID learnerId;
}
