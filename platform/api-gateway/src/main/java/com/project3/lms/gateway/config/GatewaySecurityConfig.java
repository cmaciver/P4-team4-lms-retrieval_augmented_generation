package com.project3.lms.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.config.web.server.ServerHttpSecurity.CsrfSpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import javax.crypto.spec.SecretKeySpec;

@Configuration
@EnableWebFluxSecurity
public class GatewaySecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        http
                // Stateless API — no CSRF, no session
                .csrf(CsrfSpec::disable)
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())

                // Authorization rules matching the CSV role-based admin spec
                .authorizeExchange(exchange -> exchange
                        .pathMatchers("/api/*/actuator", "/api/*/actuator/**").denyAll()
                        // Public: register + login
                        .pathMatchers(HttpMethod.POST, "/api/identity/api/v1/auth/register").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/identity/api/v1/auth/login").permitAll()
                        // Any other auth path (if you add one) stays public
                        .pathMatchers("/api/identity/api/v1/auth/**").permitAll()

                        // The same paths as the frontend calls them
                        .pathMatchers("/api/v1/auth/**").permitAll()
                        .pathMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        // Visitors can browse published courses; each service still applies its own rules
                        .pathMatchers(HttpMethod.GET,
                                "/api/v1/courses",
                                "/api/v1/courses/{courseId}",
                                "/api/v1/courses/{courseId}/modules",
                                "/api/v1/courses/{courseId}/content",
                                "/api/v1/courses/{courseId}/reviews",
                                "/api/v1/courses/{courseId}/rating",
                                "/api/v1/courses/{courseId}/rating-summary").permitAll()

                        // Actuator + health for ops/Docker healthcheck
                        .pathMatchers("/actuator/**").permitAll()
                        .pathMatchers("/swagger-ui.html", "/swagger-ui/**", "/webjars/**", "/v3/api-docs/**", "/docs/**").permitAll()

                        // Admin-only endpoints
                        .pathMatchers("/api/identity/api/v1/admin/**").hasRole("ADMIN")

                        // Everything else requires a valid JWT
                        .anyExchange().authenticated()
                )

                // Resource server validates JWTs and maps "roles" claim -> ROLE_* authorities
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                );

        return http.build();
    }

    /**
     * Maps the Identity Service's "roles" claim (e.g. ["ADMIN","LEARNER"]) into
     * Spring authorities with the ROLE_ prefix so hasRole("ADMIN") matches.
     */
    @Bean
    public ReactiveJwtAuthenticationConverterAdapter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter delegate = new JwtAuthenticationConverter();
        delegate.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return new ReactiveJwtAuthenticationConverterAdapter(delegate);
    }


    @Bean
    public ReactiveJwtDecoder jwtDecoder(@Value("${security.jwt.secret}") String secret) {
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(), "HmacSHA256");
        return NimbusReactiveJwtDecoder.withSecretKey(key).build();
    }
}
