package com.project3.lms.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private final AtomicInteger passed = new AtomicInteger();
    private final GatewayFilterChain chain = exchange -> {
        passed.incrementAndGet();
        return Mono.empty();
    };
    private Clock clock = Clock.fixed(Instant.parse("2026-12-20T10:00:05Z"), ZoneOffset.UTC);

    private RateLimitFilter filter() {
        return new RateLimitFilter(3, 2, List.of("10.9.9.9"), () -> clock);
    }

    private static ServerWebExchange call(String path, String ip, String user) {
        return call(path, ip, user, null);
    }

    private static ServerWebExchange call(String path, String ip, String user, String forwardedFor) {
        MockServerHttpRequest.BaseBuilder<?> request = MockServerHttpRequest.get(path)
                .remoteAddress(new InetSocketAddress(ip, 5000));
        if (forwardedFor != null) {
            request.header("X-Forwarded-For", forwardedFor);
        }
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        if (user == null) {
            return exchange;
        }
        Principal principal = () -> user;
        return exchange.mutate().principal(Mono.just(principal)).build();
    }

    @Test
    void eachUserGetsTheirOwnAllowance() {
        RateLimitFilter filter = filter();

        for (int i = 0; i < 3; i++) {
            filter.filter(call("/api/v1/courses", "10.0.0.1", "ann"), chain).block();
        }
        ServerWebExchange fourth = call("/api/v1/courses", "10.0.0.1", "ann");
        filter.filter(fourth, chain).block();
        filter.filter(call("/api/v1/courses", "10.0.0.1", "bob"), chain).block();

        assertThat(passed).hasValue(4);
        assertThat(fourth.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(fourth.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("55");
    }

    @Test
    void loginIsLimitedPerAddress() {
        RateLimitFilter filter = filter();

        filter.filter(call("/api/v1/auth/login", "10.0.0.2", null), chain).block();
        filter.filter(call("/api/v1/auth/login", "10.0.0.2", null), chain).block();
        ServerWebExchange third = call("/api/v1/auth/login", "10.0.0.2", null);
        filter.filter(third, chain).block();
        filter.filter(call("/api/v1/auth/login", "10.0.0.3", null), chain).block();

        assertThat(passed).hasValue(3);
        assertThat(third.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void visitorsAreCountedByAddress() {
        RateLimitFilter filter = filter();

        for (int i = 0; i < 4; i++) {
            filter.filter(call("/api/v1/courses", "10.0.0.4", null), chain).block();
        }

        assertThat(passed).hasValue(3);
    }

    @Test
    void theAllowanceComesBackNextMinute() {
        RateLimitFilter filter = filter();
        for (int i = 0; i < 4; i++) {
            filter.filter(call("/api/v1/courses", "10.0.0.5", "cy"), chain).block();
        }

        clock = Clock.fixed(Instant.parse("2026-12-20T10:01:00Z"), ZoneOffset.UTC);
        filter.filter(call("/api/v1/courses", "10.0.0.5", "cy"), chain).block();

        assertThat(passed).hasValue(4);
    }

    @Test
    void healthChecksAreNeverLimited() {
        RateLimitFilter filter = filter();

        for (int i = 0; i < 5; i++) {
            filter.filter(call("/actuator/health", "10.0.0.6", null), chain).block();
        }

        assertThat(passed).hasValue(5);
    }

    @Test
    void forwardedForFromAnUntrustedClientIsIgnored() {
        RateLimitFilter filter = filter();

        filter.filter(call("/api/v1/auth/login", "10.0.0.7", null, "1.1.1.1"), chain).block();
        filter.filter(call("/api/v1/auth/login", "10.0.0.7", null, "2.2.2.2"), chain).block();
        ServerWebExchange third = call("/api/v1/auth/login", "10.0.0.7", null, "3.3.3.3");
        filter.filter(third, chain).block();

        assertThat(passed).hasValue(2);
        assertThat(third.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void theTrustedProxyNamesTheClient() {
        RateLimitFilter filter = filter();

        filter.filter(call("/api/v1/auth/login", "10.9.9.9", null, "9.9.9.9, 10.0.0.8"), chain).block();
        filter.filter(call("/api/v1/auth/login", "10.9.9.9", null, "8.8.8.8, 10.0.0.8"), chain).block();
        ServerWebExchange third = call("/api/v1/auth/login", "10.9.9.9", null, "10.0.0.8");
        filter.filter(third, chain).block();
        filter.filter(call("/api/v1/auth/login", "10.9.9.9", null, "10.0.0.10"), chain).block();

        assertThat(passed).hasValue(3);
        assertThat(third.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }
}
