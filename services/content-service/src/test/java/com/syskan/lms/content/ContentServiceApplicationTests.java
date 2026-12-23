package com.syskan.lms.content;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Smoke test: the app starts, Flyway runs V1, and Hibernate validates the schema. */
class ContentServiceApplicationTests extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void contextLoadsAndFlywayCreatesAllTables() {
        Integer tables = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE()
                  AND table_name IN ('course_ref','enrolment_ref','course_module','lesson',
                                     'lesson_progress','outbox_event','processed_events')
                """, Integer.class);
        assertThat(tables).isEqualTo(7);
    }
}
