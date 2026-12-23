package com.syskan.lms.content.infrastructure.persistence;

import com.syskan.lms.content.domain.Lesson;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LessonRepository extends JpaRepository<Lesson, Long> {

    List<Lesson> findByModuleIdOrderByPositionAsc(Long moduleId);

    @Query("select coalesce(max(l.position), 0) from Lesson l where l.module.id = :moduleId")
    int maxPosition(@Param("moduleId") Long moduleId);

    /** Every lesson of a course in display order, with its module (one query, no N+1). */
    @Query("""
            select l from Lesson l join fetch l.module m
            where m.courseId = :courseId
            order by m.position, l.position
            """)
    List<Lesson> findByCourseId(@Param("courseId") Long courseId);

    @Query("select l from Lesson l join fetch l.module where l.id = :id")
    Optional<Lesson> findWithModule(@Param("id") Long id);
}
