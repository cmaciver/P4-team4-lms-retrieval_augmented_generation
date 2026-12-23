package com.project3.lms.catalog;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

public final class TestTokens {

    public static final String SECRET = randomSecret();
    private static final String OTHER_SECRET = randomSecret();

    private TestTokens() {
    }

    public static String admin(long userId) {
        return token(userId, "Ada Admin", "ADMIN");
    }

    public static String trainer(long userId) {
        return token(userId, "Tina Trainer", "TRAINER");
    }

    public static String learner(long userId) {
        return token(userId, "Leo Learner", "LEARNER");
    }

    public static String token(long userId, String name, String role) {
        return sign(SECRET, claims(userId, role).claim("name", name));
    }

    public static String withoutName(long userId, String role) {
        return sign(SECRET, claims(userId, role));
    }

    public static String expired(long userId) {
        return sign(SECRET, claims(userId, "TRAINER").expirationTime(Date.from(Instant.now().minusSeconds(600))));
    }

    public static String wrongIssuer(long userId) {
        return sign(SECRET, claims(userId, "TRAINER").issuer("someone-else"));
    }

    public static String signedBySomeoneElse(long userId) {
        return sign(OTHER_SECRET, claims(userId, "ADMIN"));
    }

    /** Same rule as the V5 migration uses. */
    public static UUID id(long userId) {
        return new UUID(0, userId);
    }

    public static String numericSubject(long userId) {
        return sign(SECRET, new JWTClaimsSet.Builder()
                .subject(String.valueOf(userId))
                .issuer("p2-lms")
                .claim("roles", List.of("TRAINER"))
                .expirationTime(Date.from(Instant.now().plusSeconds(900))));
    }

    private static JWTClaimsSet.Builder claims(long userId, String role) {
        return new JWTClaimsSet.Builder()
                .subject(id(userId).toString())
                .issuer("p2-lms")
                .claim("email", "user" + userId + "@lms.test")
                .claim("roles", List.of(role))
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
