package com.syskan.lms.content.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Our local copy of "learner X is enrolled in course Y", kept up to date from enrollment.events.
 * Lets us check access to course content without calling enrollment-assessment-service.
 * (Table name keeps the HLD's one-L spelling; it is internal to this service.)
 */
@Entity
@Table(name = "enrolment_ref")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EnrolmentRef {

    @EmbeddedId
    private EnrolmentRefId id;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private EnrolmentStatus status;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt;

    public static EnrolmentRef create(EnrolmentRefId id, EnrolmentStatus status, Instant now) {
        EnrolmentRef enrolment = new EnrolmentRef();
        enrolment.id = id;
        enrolment.changeStatus(status, now);
        return enrolment;
    }

    public void changeStatus(EnrolmentStatus status, Instant now) {
        this.status = status;
        this.syncedAt = now;
    }

    public boolean isPending() {
        return status == EnrolmentStatus.PENDING;
    }
}
