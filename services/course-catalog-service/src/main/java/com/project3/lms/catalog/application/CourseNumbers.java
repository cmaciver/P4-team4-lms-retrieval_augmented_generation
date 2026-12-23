package com.project3.lms.catalog.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.databind.JsonNode;

/** Local copies of M4 and M5 data. */
@Service
public class CourseNumbers {

    public record Numbers(long courseId, long enrollmentCount, Double averageRating, long reviewCount) {
    }

    public record Enrollment(long enrollmentId, String status, Long reviewId) {
    }

    private final JdbcClient db;

    CourseNumbers(JdbcClient db) {
        this.db = db;
    }

    public Map<Long, Numbers> of(Collection<Long> courseIds) {
        if (courseIds.isEmpty()) {
            return Map.of();
        }
        return db.sql("""
                        select c.id as course_id,
                               (select count(*) from course_enrollment e where e.course_id = c.id and e.status <> 'REJECTED') as enrollment_count,
                               r.average_rating,
                               coalesce(r.review_count, 0) as review_count
                        from course c left join course_rating r on r.course_id = c.id
                        where c.id in (:ids)""")
                .param("ids", courseIds)
                .query(Numbers.class).list().stream()
                .collect(Collectors.toMap(Numbers::courseId, Function.identity()));
    }

    public Optional<Enrollment> enrollment(long courseId, UUID learnerId) {
        return db.sql("""
                        select enrollment_id, status, review_id from course_enrollment
                        where course_id = ? and learner_id = ? and status <> 'REJECTED'
                        order by enrollment_id desc limit 1""")
                .params(courseId, learnerId.toString())
                .query(Enrollment.class).optional();
    }

    public void enrolled(JsonNode e) {
        // never undo a completed enrollment
        db.sql("""
                        insert into course_enrollment (enrollment_id, course_id, learner_id, status)
                        values (?, ?, ?, 'CONFIRMED') on duplicate key update enrollment_id = enrollment_id""")
                .params(id(e, "enrollmentId"), id(e, "courseId"), user(e, "learnerId")).update();
    }

    public void completed(JsonNode e) {
        db.sql("""
                        insert into course_enrollment (enrollment_id, course_id, learner_id, status)
                        values (?, ?, ?, 'COMPLETED') on duplicate key update status = 'COMPLETED'""")
                .params(id(e, "enrollmentId"), id(e, "courseId"), user(e, "learnerId")).update();
    }

    public void cancelled(JsonNode e) {
        db.sql("""
                        insert into course_enrollment (enrollment_id, course_id, learner_id, status)
                        values (?, ?, ?, 'REJECTED') on duplicate key update status = 'REJECTED'""")
                .params(id(e, "enrollmentId"), id(e, "courseId"), user(e, "learnerId")).update();
    }

    public void reviewed(JsonNode e) {
        completed(e); // a review means it was finished
        db.sql("update course_enrollment set review_id = ? where enrollment_id = ?")
                .params(id(e, "reviewId"), id(e, "enrollmentId")).update();
    }

    public void reviewDeleted(JsonNode e) {
        db.sql("update course_enrollment set review_id = null where review_id = ?").param(id(e, "reviewId")).update();
    }

    public void rated(JsonNode e, Instant when) {
        JsonNode average = e.required("averageRating");
        db.sql("""
                        insert into course_rating (course_id, average_rating, review_count, rated_at)
                        values (:course, :average, :count, :when) as incoming
                        on duplicate key update
                        -- set rated_at last
                        average_rating = if(course_rating.rated_at <= incoming.rated_at, incoming.average_rating, course_rating.average_rating),
                        review_count = if(course_rating.rated_at <= incoming.rated_at, incoming.review_count, course_rating.review_count),
                        rated_at = greatest(course_rating.rated_at, incoming.rated_at)""")
                .param("course", id(e, "courseId"))
                .param("average", average.isNull() ? null : average.asDouble())
                .param("count", id(e, "reviewCount"))
                .param("when", Timestamp.from(when))
                .update();
    }

    private static long id(JsonNode event, String field) {
        return event.required(field).asLong();
    }

    // bad ids go to the DLT
    private static String user(JsonNode event, String field) {
        return UUID.fromString(event.required(field).asText()).toString();
    }
}
