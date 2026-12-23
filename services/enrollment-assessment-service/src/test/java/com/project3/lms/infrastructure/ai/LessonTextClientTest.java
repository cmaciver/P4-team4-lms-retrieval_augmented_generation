package com.project3.lms.infrastructure.ai;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigurationProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.timelimiter.TimeLimiterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LessonTextClientTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer content = MockRestServiceServer.bindTo(builder).build();
    private final LessonTextClient client = new LessonTextClient(builder, new Resilience4JCircuitBreakerFactory(
            CircuitBreakerRegistry.ofDefaults(), TimeLimiterRegistry.ofDefaults(),
            null, new Resilience4JConfigurationProperties()), "http://content");

    @Test
    void readsTheLessonWithTheCallersToken() {
        content.expect(requestTo("http://content/api/v1/lessons/7/text"))
                .andExpect(header("Authorization", "Bearer abc"))
                .andRespond(withSuccess("""
                        {"lessonId": 7, "courseId": 1, "title": "Loops", "text": "A loop repeats.", "length": 15}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.fetch(7L, "Bearer abc")).isEqualTo(new LessonText(7L, 1L, "Loops", "A loop repeats."));
    }

    @Test
    void aLessonContentRefusesIsABadRequest() {
        content.expect(requestTo("http://content/api/v1/lessons/8/text")).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client.fetch(8L, "Bearer abc")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("403");
    }

    @Test
    void contentBeingDownMeansAiIsUnavailable() {
        content.expect(requestTo("http://content/api/v1/lessons/9/text")).andRespond(withServerError());

        assertThatThrownBy(() -> client.fetch(9L, "Bearer abc")).isInstanceOf(AiUnavailableException.class);
    }
}
