package com.project3.lms.gateway.config;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.Disposable;
import reactor.core.Disposables;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
public class RateLimitFilter implements GlobalFilter, Ordered, DisposableBean {

    private final int perUser;
    private final int authPerAddress;
    private final List<String> trustedProxies;
    private final Supplier<Clock> clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private volatile Set<String> trustedAddresses = Set.of();
    private Disposable refresh = Disposables.disposed();

    @Autowired
    public RateLimitFilter(@Value("${lms.rate-limit.per-user:100}") int perUser,
                           @Value("${lms.rate-limit.auth-per-ip:20}") int authPerAddress,
                           @Value("${lms.rate-limit.trusted-proxies:}") List<String> trustedProxies) {
        this(perUser, authPerAddress, trustedProxies, Clock::systemUTC);
        if (!this.trustedProxies.isEmpty()) {
            refresh = Schedulers.boundedElastic().schedulePeriodically(this::resolveTrustedProxies, 30, 30, TimeUnit.SECONDS);
        }
    }

    RateLimitFilter(int perUser, int authPerAddress, List<String> trustedProxies, Supplier<Clock> clock) {
        this.perUser = perUser;
        this.authPerAddress = authPerAddress;
        this.trustedProxies = trustedProxies.stream().map(String::trim).filter(proxy -> !proxy.isEmpty()).toList();
        this.clock = clock;
        resolveTrustedProxies();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (path.startsWith("/actuator")) {
            return chain.filter(exchange);
        }
        String address = address(exchange);
        if (path.startsWith("/api/v1/auth/") || path.startsWith("/api/identity/api/v1/auth/")) {
            return limit(exchange, chain, "auth:" + address, authPerAddress);
        }
        return exchange.getPrincipal()
                .map(principal -> "user:" + principal.getName())
                .defaultIfEmpty("ip:" + address)
                .flatMap(key -> limit(exchange, chain, key, perUser));
    }

    private Mono<Void> limit(ServerWebExchange exchange, GatewayFilterChain chain, String key, int max) {
        Instant now = clock.get().instant();
        long minute = now.getEpochSecond() / 60;
        if (windows.size() > 10_000) {
            windows.values().removeIf(window -> window.minute() < minute);
        }
        Window window = windows.compute(key, (k, old) ->
                old == null || old.minute() != minute ? new Window(minute, 1) : new Window(minute, old.count() + 1));
        if (window.count() <= max) {
            return chain.filter(exchange);
        }
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().set(HttpHeaders.RETRY_AFTER, String.valueOf(60 - now.getEpochSecond() % 60));
        return exchange.getResponse().setComplete();
    }

    private String address(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        String address = remote == null ? "unknown" : remote.getAddress().getHostAddress();
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (forwarded == null) {
            return address;
        }
        String[] hops = forwarded.split(",");
        for (int i = hops.length - 1; i >= 0 && trustedAddresses.contains(address); i--) {
            address = hops[i].trim();
        }
        return address;
    }

    private void resolveTrustedProxies() {
        Set<String> addresses = new HashSet<>();
        for (String proxy : trustedProxies) {
            try {
                for (InetAddress resolved : InetAddress.getAllByName(proxy)) {
                    addresses.add(resolved.getHostAddress());
                }
            } catch (UnknownHostException notYetResolvable) {
                continue;
            }
        }
        trustedAddresses = Set.copyOf(addresses);
    }

    @Override
    public void destroy() {
        refresh.dispose();
    }

    @Override
    public int getOrder() {
        return -1;
    }

    record Window(long minute, int count) {
    }
}
