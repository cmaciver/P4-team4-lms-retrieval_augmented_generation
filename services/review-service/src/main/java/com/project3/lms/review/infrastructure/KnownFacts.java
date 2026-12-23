package com.project3.lms.review.infrastructure;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Copies of M2 and M4 data. */
@Repository
public class KnownFacts {

    public record FinishedCourse(long enrollmentId, UUID learnerId, long courseId) {
    }

    private record Title(long courseId, String title) {
    }

    private final JdbcClient db;

    KnownFacts(JdbcClient db) {
        this.db = db;
    }

    public Optional<FinishedCourse> finishedCourse(long enrollmentId) {
        return db.sql("select enrollment_id, learner_id, course_id from eligibility_projection where enrollment_id = ?")
                .param(enrollmentId).query(FinishedCourse.class).optional();
    }

    /** Published or finished by someone. */
    public boolean knowsCourse(long courseId) {
        return db.sql("""
                        select exists (select 1 from course_title where course_id = :id)
                            or exists (select 1 from eligibility_projection where course_id = :id)""")
                .param("id", courseId).query(Boolean.class).single();
    }

    public void saveFinishedCourse(FinishedCourse f) {
        db.sql("insert ignore into eligibility_projection (enrollment_id, learner_id, course_id) values (?, ?, ?)")
                .params(f.enrollmentId(), f.learnerId().toString(), f.courseId()).update();
    }

    public Map<Long, String> titles(Collection<Long> courseIds) {
        if (courseIds.isEmpty()) {
            return Map.of();
        }
        return db.sql("select course_id, title from course_title where course_id in (:ids)").param("ids", courseIds)
                .query(Title.class).stream()
                .collect(Collectors.toMap(Title::courseId, Title::title));
    }

    public void saveTitle(long courseId, String title) {
        db.sql("""
                        insert into course_title (course_id, title) values (?, ?) as incoming
                        on duplicate key update title = incoming.title""")
                .params(courseId, title).update();
    }
}
