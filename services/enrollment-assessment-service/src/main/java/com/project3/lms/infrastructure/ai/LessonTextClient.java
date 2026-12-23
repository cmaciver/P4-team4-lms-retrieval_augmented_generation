package com.project3.lms.infrastructure.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class LessonTextClient {

    private final RestClient restClient;
    private final CircuitBreaker breaker;

    public LessonTextClient(
            RestClient.Builder builder,
            CircuitBreakerFactory<?, ?> breakers,
            @Value("${app.content.url}") String contentUrl
    ) {
        this.restClient = builder.baseUrl(contentUrl).build();
        this.breaker = breakers.create("contentService");
    }

    public LessonText fetch(Long lessonId, String authorization) {
        return breaker.run(() -> restClient.get()
                .uri("/api/v1/lessons/{lessonId}/text", lessonId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (request, response) -> {
                    throw new IllegalArgumentException(
                            "Lesson " + lessonId + " can't be used for drafting (content-service said "
                                    + response.getStatusCode().value() + ").");
                })
                .body(LessonText.class), failure -> {
            if (failure instanceof IllegalArgumentException notUsable) {
                throw notUsable;
            }
            throw new AiUnavailableException();
        });
    }
}
