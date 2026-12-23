package com.project3.lms.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.cloud.config.enabled=false",
        "eureka.client.enabled=false",
        "management.tracing.enabled=false",
        "security.jwt.secret=gateway-retry-test-secret-0123456789abcdef",
        "lms.rate-limit.per-user=1000",
        "lms.rate-limit.auth-per-ip=1000"
})
class GatewayRetryTest {

    private static final Map<String, AtomicInteger> hits = new ConcurrentHashMap<>();
    private static final HttpServer backend = startBackend();

    @Autowired
    private WebTestClient client;

    @DynamicPropertySource
    static void instances(DynamicPropertyRegistry registry) throws IOException {
        String live = "http://127.0.0.1:" + backend.getAddress().getPort();
        String dead = "http://127.0.0.1:" + unusedPort();
        for (String service : new String[] {"course-catalog-service", "identity-service"}) {
            registry.add("spring.cloud.discovery.client.simple.instances." + service + "[0].uri", () -> dead);
            registry.add("spring.cloud.discovery.client.simple.instances." + service + "[1].uri", () -> live);
        }
        registry.add("spring.cloud.discovery.client.simple.instances.review-service[0].uri", () -> live);
    }

    @AfterAll
    static void stopBackend() {
        backend.stop(0);
    }

    @Test
    void readsMoveToTheLiveReplicaWithoutOpeningTheBreaker() {
        for (int i = 0; i < 40; i++) {
            client.get().uri("/api/v1/courses").exchange().expectStatus().isOk();
        }
    }

    @Test
    void writesAreNeverRetried() {
        int unavailable = 0;
        for (int i = 0; i < 10; i++) {
            if (client.post().uri("/api/v1/auth/login").exchange().returnResult(String.class).getStatus().value() == 503) {
                unavailable++;
            }
        }

        assertThat(unavailable).isPositive();
        assertThat(hits.get("POST /api/v1/auth/login")).hasValue(10 - unavailable);
    }

    @Test
    void readsAreRetriedOn503ButNotOn500() {
        client.get().uri("/api/v1/courses/503/rating-summary").exchange().expectStatus().isEqualTo(503);
        client.get().uri("/api/v1/courses/500/rating-summary").exchange().expectStatus().isEqualTo(500);

        assertThat(hits.get("GET /api/v1/courses/503/rating-summary")).hasValue(3);
        assertThat(hits.get("GET /api/v1/courses/500/rating-summary")).hasValue(1);
    }

    private static HttpServer startBackend() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                hits.computeIfAbsent(exchange.getRequestMethod() + " " + path, key -> new AtomicInteger()).incrementAndGet();
                exchange.sendResponseHeaders(path.contains("/503/") ? 503 : path.contains("/500/") ? 500 : 200, -1);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int unusedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
