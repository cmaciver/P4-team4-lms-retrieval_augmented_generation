package com.project3.lms.catalog.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import com.project3.lms.catalog.ServiceTest;
import com.project3.lms.catalog.TestTokens;
import com.project3.lms.catalog.infrastructure.messaging.KafkaProbe.Received;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class CourseEventsTest extends ServiceTest {

    private static final String TINA = TestTokens.trainer(10);

    @Test
    void creatingPublishingAndArchivingAreAnnouncedInOrder() throws Exception {
        String title = "Java " + UUID.randomUUID();
        long id = createCourse(TINA, title, "Programming");
        mvc.perform(MockMvcRequestBuilders.patch("/api/v1/courses/" + id + "/publish")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TINA)
                .header("traceparent", "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01"));
        patch("/api/v1/courses/" + id + "/archive", TINA);

        try (KafkaProbe events = new KafkaProbe(brokers(), "course.events")) {
            List<Received> heard = events.await(3, r -> r.payload().path("title").asText().equals(title));

            assertThat(heard).extracting(Received::type).containsExactly("CourseUpdated", "CoursePublished", "CourseArchived");
            heard.forEach(EventContracts::check);
            Received published = heard.get(1);
            assertThat(published.key()).isEqualTo(String.valueOf(id));
            assertThat(published.payload().path("courseId").asLong()).isEqualTo(id);
            assertThat(published.payload().path("trainerId").asText()).isEqualTo(TestTokens.id(10).toString());
            assertThat(published.event().path("schemaVersion").asInt()).isEqualTo(1);
            assertThat(published.event().path("occurredAt").asText()).startsWith("20");
            assertThat(published.event().path("traceId").asText()).isEqualTo("0af7651916cd43dd8448eb211c80319c");
            assertThat(published.traceparent()).matches("00-0af7651916cd43dd8448eb211c80319c-[0-9a-f]{16}-01");
            assertThat(UUID.fromString(published.event().path("eventId").asText())).isNotNull();
        }
    }

    @Test
    void anEditIsAnnouncedWithTheNewTitle() throws Exception {
        String title = "Renamed " + UUID.randomUUID();
        long id = createCourse(TINA, "Java", "Programming");
        call("PUT", "/api/v1/courses/" + id, TINA, "{\"title\": \"" + title + "\"}");

        try (KafkaProbe events = new KafkaProbe(brokers(), "course.events")) {
            Received updated = events.await(1, r -> r.payload().path("title").asText().equals(title)).getFirst();

            assertThat(updated.type()).isEqualTo("CourseUpdated");
            assertThat(updated.payload().path("courseId").asLong()).isEqualTo(id);
            EventContracts.check(updated);
        }
    }

    @Test
    void aRefusedChangeAnnouncesNothing() throws Exception {
        long id = createCourse(TINA, "Java", "Programming");

        patch("/api/v1/courses/" + id + "/archive", TestTokens.trainer(11));
        patch("/api/v1/courses/" + id + "/publish", TestTokens.learner(20));

        assertThat(jdbc.queryForObject("select count(*) from outbox_event", Long.class))
                .as("only the course's creation").isEqualTo(1);
    }
}
