package com.syskan.lms.content.infrastructure.persistence;

import com.syskan.lms.content.domain.EnrolmentRef;
import com.syskan.lms.content.domain.EnrolmentRefId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrolmentRefRepository extends JpaRepository<EnrolmentRef, EnrolmentRefId> {
}
