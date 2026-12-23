package com.syskan.lms.content.infrastructure.persistence;

import com.syskan.lms.content.domain.CourseRef;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRefRepository extends JpaRepository<CourseRef, Long> {
}
