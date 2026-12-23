package com.project3.lms.infrastructure.persistence;

import com.project3.lms.domain.CourseRef;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRefRepository extends JpaRepository<CourseRef, Long> {
}
