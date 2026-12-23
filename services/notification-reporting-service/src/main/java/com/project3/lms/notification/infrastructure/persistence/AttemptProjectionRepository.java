package com.project3.lms.notification.infrastructure.persistence;

import com.project3.lms.notification.domain.AttemptProjection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttemptProjectionRepository extends JpaRepository<AttemptProjection, String> {

    long countByPassedTrue();
}
