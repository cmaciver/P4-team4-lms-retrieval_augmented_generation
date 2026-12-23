package com.project3.lms.catalog.infrastructure;

import java.util.Collection;
import java.util.UUID;

import com.project3.lms.catalog.domain.Course;
import com.project3.lms.catalog.domain.CourseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CourseRepository extends JpaRepository<Course, Long> {

    @Query("""
            select c from Course c left join fetch c.category cat
            where c.status = PUBLISHED
              and (lower(c.title) like :pattern escape '!'
                or lower(c.description) like :pattern escape '!'
                or lower(cat.name) like :pattern escape '!')
              and (:category = '' or lower(cat.name) = :category)""")
    Page<Course> searchPublished(String pattern, String category, Pageable page);

    /** Pass 0 as skip when creating. */
    @Query("select count(c) > 0 from Course c where c.trainerId = :trainerId and lower(c.title) = lower(:title) and c.id <> :skip")
    boolean titleTaken(UUID trainerId, String title, long skip);

    @Query("select c from Course c left join fetch c.category cat where c.trainerId = :trainerId")
    Page<Course> findByTrainer(UUID trainerId, Pageable page);

    @Query("select c from Course c left join fetch c.category cat where c.status in :statuses")
    Page<Course> findByStatuses(Collection<CourseStatus> statuses, Pageable page);
}
