package com.syskan.lms.content.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.JWTParser;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Checks login tokens the same way course-catalog-service does (team PR #6):
 * <ul>
 *   <li>shared-secret tokens signed HS256, HS384 or HS512 (identity-service picks one by key length);</li>
 *   <li>the issuer is checked only when the token has one (identity-service tokens carry none);</li>
 *   <li>optionally RS256/ES256 tokens checked against identity-service's public keys (lms.jwt.jwk-set-uri);</li>
 *   <li>the subject ("sub") must be the user's UUID.</li>
 * </ul>
 */
@Configuration
class TokenConfig {

    @Bean
    JwtDecoder jwtDecoder(@Value("${lms.jwt.secret}") String secret, @Value("${lms.jwt.issuer}") String issuer,
            @Value("${lms.jwt.jwk-set-uri:}") String jwkSetUri) {
        Map<JWSAlgorithm, JwtDecoder> decoders = sharedSecret(secret, issuer);
        JwtDecoder identity = jwkSetUri.isBlank() ? null : NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                .jwsAlgorithms(algorithms -> {
                    algorithms.add(SignatureAlgorithm.RS256);
                    algorithms.add(SignatureAlgorithm.ES256);
                })
                .build();
        return token -> {
            JwtDecoder decoder = decoders.getOrDefault(algorithm(token), identity);
            if (decoder == null) {
                throw new BadJwtException("Unsupported token algorithm");
            }
            return requireUserUuid(decoder.decode(token));
        };
    }

    /** User ids are UUIDs (team decision). Anything else is not one of our login tokens. */
    private static Jwt requireUserUuid(Jwt jwt) {
        try {
            UUID.fromString(jwt.getSubject());
            return jwt;
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadJwtException("Token subject must be a user UUID", e);
        }
    }

    private static Map<JWSAlgorithm, JwtDecoder> sharedSecret(String secret, String issuer) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("lms.jwt.secret must be at least 32 characters long");
        }
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(), issuerWhenPresent(issuer));
        Map<JWSAlgorithm, JwtDecoder> decoders = new HashMap<>();
        for (MacAlgorithm mac : MacAlgorithm.values()) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withSecretKey(new SecretKeySpec(bytes, mac.getName().replace("HS", "HmacSHA")))
                    .macAlgorithm(mac).build();
            decoder.setJwtValidator(validator);
            decoders.put(JWSAlgorithm.parse(mac.getName()), decoder);
        }
        return decoders;
    }

    /** identity-service tokens have no "iss"; P2-style tokens must have the right one. */
    private static OAuth2TokenValidator<Jwt> issuerWhenPresent(String issuer) {
        JwtIssuerValidator exact = new JwtIssuerValidator(issuer);
        return jwt -> jwt.hasClaim("iss") ? exact.validate(jwt) : OAuth2TokenValidatorResult.success();
    }

    private static JWSAlgorithm algorithm(String token) {
        try {
            return (JWSAlgorithm) JWTParser.parse(token).getHeader().getAlgorithm();
        } catch (ParseException | ClassCastException e) {
            throw new BadJwtException("Malformed token", e);
        }
    }
}
