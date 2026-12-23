package com.syskan.lms.content.infrastructure.persistence;

import java.util.UUID;
import com.syskan.lms.content.domain.LessonProgress;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, Long> {

    Optional<LessonProgress> findByLearnerIdAndLessonId(UUID learnerId, Long lessonId);

    @Query("""
            select p from LessonProgress p join p.lesson l join l.module m
            where p.learnerId = :learnerId and m.courseId = :courseId
            """)
    List<LessonProgress> findByLearnerIdAndCourseId(@Param("learnerId") UUID learnerId,
            @Param("courseId") Long courseId);
}
