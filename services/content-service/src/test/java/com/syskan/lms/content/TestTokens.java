package com.syskan.lms.content;

import java.util.UUID;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/** Login tokens shaped like identity-service's: sub = the user's UUID, roles = [ROLE]. */
public final class TestTokens {

    /** Fixed so it can go into the @SpringBootTest properties; only used by tests. */
    public static final String SECRET = "content-service-test-secret-0123456789abcdef-long-enough-for-hs512-signing";

    private TestTokens() {
    }

    public static String admin(UUID userId) {
        return token(userId, "ADMIN");
    }

    public static String trainer(UUID userId) {
        return token(userId, "TRAINER");
    }

    public static String learner(UUID userId) {
        return token(userId, "LEARNER");
    }

    public static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String token(UUID userId, String role) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(userId.toString())
                    .issuer("p2-lms")
                    .claim("roles", List.of(role))
                    .issueTime(new Date())
                    .expirationTime(Date.from(Instant.now().plusSeconds(900)))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(SECRET));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
