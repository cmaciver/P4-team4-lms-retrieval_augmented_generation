package com.project3.lms.notification.infrastructure.persistence;

import com.project3.lms.notification.domain.CourseProjection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseProjectionRepository extends JpaRepository<CourseProjection, String> {

    long countByStatus(String status);

    List<CourseProjection> findByStatus(String status);
}
