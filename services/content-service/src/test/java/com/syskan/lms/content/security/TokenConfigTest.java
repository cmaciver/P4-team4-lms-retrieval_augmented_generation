package com.syskan.lms.content.security;

import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import com.syskan.lms.content.TestTokens;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/** Which login tokens content-service accepts (same rules as course-catalog-service). */
class TokenConfigTest {

    private static final UUID USER = UUID.fromString("3f2a9c1e-0000-4000-8000-000000000042");

    private RSAKey key;
    private HttpServer identity;
    private JwtDecoder decoder;

    /** A stand-in for identity-service publishing its public keys. */
    @BeforeEach
    void startIdentityKeys() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("identity").generate();
        byte[] keys = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        identity = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        identity.createContext("/.well-known/jwks.json", exchange -> {
            exchange.sendResponseHeaders(200, keys.length);
            exchange.getResponseBody().write(keys);
            exchange.close();
        });
        identity.start();
        String uri = "http://localhost:" + identity.getAddress().getPort() + "/.well-known/jwks.json";
        decoder = new TokenConfig().jwtDecoder(TestTokens.SECRET, "p2-lms", uri);
    }

    @AfterEach
    void stopIdentityKeys() {
        identity.stop(0);
    }

    @Test
    void aSecretShorterThan32CharactersIsRefusedAtStartup() {
        assertThatThrownBy(() -> new TokenConfig().jwtDecoder("too-short", "p2-lms", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 characters");
    }

    @Test
    void anIdentityKeyTokenIsAccepted() throws Exception {
        assertThat(decoder.decode(rsaToken(key)).getSubject()).isEqualTo(USER.toString());
    }

    @Test
    void aP2StyleTokenIsStillAccepted() {
        UUID trainer = UUID.randomUUID();
        assertThat(decoder.decode(TestTokens.trainer(trainer)).getSubject()).isEqualTo(trainer.toString());
    }

    /** identity-service signs with the shared secret and HS256/384/512, and sets no issuer. */
    @ParameterizedTest
    @ValueSource(strings = {"HS256", "HS384", "HS512"})
    void anIdentityServiceSharedSecretTokenIsAccepted(String algorithm) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.parse(algorithm)), claims().build());
        jwt.sign(new MACSigner(TestTokens.SECRET.getBytes(StandardCharsets.UTF_8)));

        assertThat(withoutIdentityKeys().decode(jwt.serialize()).getClaimAsStringList("roles"))
                .containsExactly("LEARNER");
    }

    @Test
    void aSharedSecretTokenFromAnotherIssuerIsRejected() throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), claims().issuer("someone-else").build());
        jwt.sign(new MACSigner(TestTokens.SECRET.getBytes(StandardCharsets.UTF_8)));

        assertThatThrownBy(() -> withoutIdentityKeys().decode(jwt.serialize())).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenSignedWithAnUnknownKeyIsRejected() throws Exception {
        String forged = rsaToken(new RSAKeyGenerator(2048).keyID("identity").generate());

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void anRsaTokenIsRejectedWhenNoIdentityKeysAreConfigured() throws Exception {
        assertThatThrownBy(() -> withoutIdentityKeys().decode(rsaToken(key)))
                .isInstanceOf(BadJwtException.class)
                .hasMessageContaining("Unsupported");
    }

    /** Old P2-style number ids are refused (user ids are UUIDs). */
    @Test
    void aTokenWhoseSubjectIsNotAUuidIsRejected() throws Exception {
        SignedJWT numeric = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims().subject("42").build());
        numeric.sign(new MACSigner(TestTokens.SECRET.getBytes(StandardCharsets.UTF_8)));
        SignedJWT noSubject = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256),
                new JWTClaimsSet.Builder(claims().build()).subject(null).build());
        noSubject.sign(new MACSigner(TestTokens.SECRET.getBytes(StandardCharsets.UTF_8)));

        assertThatThrownBy(() -> withoutIdentityKeys().decode(numeric.serialize()))
                .isInstanceOf(BadJwtException.class).hasMessageContaining("UUID");
        assertThatThrownBy(() -> withoutIdentityKeys().decode(noSubject.serialize()))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    void malformedAndUnsignedTokensAreRejected() {
        assertThatThrownBy(() -> decoder.decode("not-a-token")).isInstanceOf(BadJwtException.class);
        String unsigned = new PlainJWT(claims().build()).serialize();
        assertThatThrownBy(() -> decoder.decode(unsigned)).isInstanceOf(BadJwtException.class);
    }

    private static JwtDecoder withoutIdentityKeys() {
        return new TokenConfig().jwtDecoder(TestTokens.SECRET, "p2-lms", "");
    }

    private static JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder()
                .subject(USER.toString())
                .claim("email", "learner@lms.test")
                .claim("roles", List.of("LEARNER"))
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(900)));
    }

    private static String rsaToken(RSAKey signingKey) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("identity").build(),
                claims().build());
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
