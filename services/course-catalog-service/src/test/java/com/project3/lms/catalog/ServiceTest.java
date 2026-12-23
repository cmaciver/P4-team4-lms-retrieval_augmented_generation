package com.project3.lms.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.net.URI;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;

/** MySQL from Testcontainers or TEST_DB_URL. */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability(metrics = false)
@ActiveProfiles("test")
public abstract class ServiceTest {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    protected String brokers() {
        return System.getProperty("spring.embedded.kafka.brokers");
    }

    @DynamicPropertySource
    static void environment(DynamicPropertyRegistry registry) {
        registry.add("lms.jwt.secret", () -> TestTokens.SECRET);
        // one broker for every test context
        registry.add("spring.kafka.bootstrap-servers", () -> System.getProperty("spring.embedded.kafka.brokers"));
        String url = System.getenv("TEST_DB_URL");
        if (url != null) {
            registry.add("spring.datasource.url", () -> url);
            registry.add("spring.datasource.username", () -> System.getenv("TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv("TEST_DB_PASSWORD"));
        } else {
            registry.add("spring.datasource.url", () -> Docker.MYSQL.getJdbcUrl());
            registry.add("spring.datasource.username", () -> Docker.MYSQL.getUsername());
            registry.add("spring.datasource.password", () -> Docker.MYSQL.getPassword());
        }
    }

    private static final class Docker {
        static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

        static {
            MYSQL.start();
        }
    }

    @BeforeEach
    void emptyDatabase() {
        List<String> tables = jdbc.queryForList("""
                select table_name from information_schema.tables
                where table_schema = database() and table_name not in ('flyway_schema_history', 'outbox_lock')""",
                String.class);
        // delete keeps ids counting up
        // retry while a consumer holds locks
        for (int attempt = 1; ; attempt++) {
            try {
                deleteAll(tables);
                return;
            } catch (org.springframework.dao.CannotAcquireLockException e) {
                if (attempt == 5) {
                    throw e;
                }
            }
        }
    }

    private void deleteAll(List<String> tables) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("set foreign_key_checks = 0");
                for (String table : tables) {
                    statement.execute("delete from " + table);
                }
                statement.execute("set foreign_key_checks = 1");
            }
            return null;
        });
    }

    protected ResultActions call(String method, String path, String token, String json) throws Exception {
        var request = request(HttpMethod.valueOf(method), URI.create(path));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(request);
    }

    protected ResultActions get(String path, String token) throws Exception {
        return call("GET", path, token, null);
    }

    protected ResultActions patch(String path, String token) throws Exception {
        return call("PATCH", path, token, null);
    }

    protected static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    protected long createCourse(String token, String title, String category) throws Exception {
        ResultActions created = call("POST", "/api/v1/courses", token, course(title, category));
        return ((Number) read(created, "$.courseId")).longValue();
    }

    protected long publishedCourse(String token, String title, String category) throws Exception {
        long id = createCourse(token, title, category);
        patch("/api/v1/courses/" + id + "/publish", token);
        return id;
    }

    protected static String course(String title, String category) {
        return """
                {"title": "%s", "description": "About %s", "category": "%s"}""".formatted(title, title, category);
    }
}
