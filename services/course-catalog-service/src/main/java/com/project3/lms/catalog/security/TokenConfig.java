package com.project3.lms.catalog.security;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.JWTParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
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

/** Shared secret tokens plus optional identity keys. */
@Configuration
class TokenConfig {

    @Bean
    JwtDecoder jwtDecoder(@Value("${lms.jwt.secret}") String secret, @Value("${lms.jwt.issuer}") String issuer,
                          @Value("${lms.jwt.jwk-set-uri:}") String jwkSetUri) {
        Map<JWSAlgorithm, JwtDecoder> decoders = sharedSecret(secret, issuer);
        NimbusJwtDecoder identity = jwkSetUri.isBlank() ? null : NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                .jwsAlgorithms(algorithms -> {
                    algorithms.add(SignatureAlgorithm.RS256);
                    algorithms.add(SignatureAlgorithm.ES256);
                })
                .build();
        if (identity != null) {
            identity.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), userSubject()));
        }
        return token -> {
            JwtDecoder decoder = decoders.getOrDefault(algorithm(token), identity);
            if (decoder == null) {
                throw new BadJwtException("Unsupported token algorithm");
            }
            return decoder.decode(token);
        };
    }

    // identity picks HS256 HS384 or HS512
    private static Map<JWSAlgorithm, JwtDecoder> sharedSecret(String secret, String issuer) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("lms.jwt.secret must be at least 32 characters long");
        }
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(), issuerWhenPresent(issuer), userSubject());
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

    // identity tokens carry no issuer
    private static OAuth2TokenValidator<Jwt> issuerWhenPresent(String issuer) {
        JwtIssuerValidator exact = new JwtIssuerValidator(issuer);
        return jwt -> jwt.hasClaim("iss") ? exact.validate(jwt) : OAuth2TokenValidatorResult.success();
    }

    // user ids are identity service UUIDs
    private static OAuth2TokenValidator<Jwt> userSubject() {
        OAuth2TokenValidatorResult bad = OAuth2TokenValidatorResult.failure(
                new OAuth2Error("invalid_token", "The token subject must be a user UUID", null));
        return jwt -> {
            try {
                UUID.fromString(jwt.getSubject());
                return OAuth2TokenValidatorResult.success();
            } catch (IllegalArgumentException | NullPointerException e) {
                return bad;
            }
        };
    }

    private static JWSAlgorithm algorithm(String token) {
        try {
            return (JWSAlgorithm) JWTParser.parse(token).getHeader().getAlgorithm();
        } catch (ParseException | ClassCastException e) {
            throw new BadJwtException("Malformed token", e);
        }
    }
}
