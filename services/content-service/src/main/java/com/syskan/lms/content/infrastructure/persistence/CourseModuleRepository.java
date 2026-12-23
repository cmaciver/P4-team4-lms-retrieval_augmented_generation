package com.syskan.lms.content.infrastructure.persistence;

import com.syskan.lms.content.domain.CourseModule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseModuleRepository extends JpaRepository<CourseModule, Long> {

    List<CourseModule> findByCourseIdOrderByPositionAsc(Long courseId);

    @Query("select coalesce(max(m.position), 0) from CourseModule m where m.courseId = :courseId")
    int maxPosition(@Param("courseId") Long courseId);
}
