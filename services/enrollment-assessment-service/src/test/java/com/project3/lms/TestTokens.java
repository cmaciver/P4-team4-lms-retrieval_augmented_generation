package com.project3.lms;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** Login tokens like the ones identity-service signs. */
final class TestTokens {

    static final String SECRET = randomSecret();

    private TestTokens() {
    }

    static String token(UUID userId, String... roles) {
        return sign(SECRET, claims(userId.toString(), roles));
    }

    static String signedBySomeoneElse(UUID userId) {
        return sign(randomSecret(), claims(userId.toString(), "ADMIN"));
    }

    static String expired(UUID userId) {
        return sign(SECRET, claims(userId.toString(), "LEARNER")
                .expirationTime(Date.from(Instant.now().minusSeconds(600))));
    }

    private static JWTClaimsSet.Builder claims(String subject, String... roles) {
        return new JWTClaimsSet.Builder()
                .subject(subject)
                .issuer("p2-lms")
                .claim("roles", List.of(roles))
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(900)));
    }

    private static String sign(String secret, JWTClaimsSet.Builder claims) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String randomSecret() {
        return UUID.randomUUID() + "" + UUID.randomUUID();
    }
}
