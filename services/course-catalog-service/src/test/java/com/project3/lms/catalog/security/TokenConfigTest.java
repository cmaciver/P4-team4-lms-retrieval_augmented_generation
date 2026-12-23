package com.project3.lms.catalog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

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
import com.project3.lms.catalog.TestTokens;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

class TokenConfigTest {

    private RSAKey key;
    private HttpServer identity;
    private JwtDecoder decoder;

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
    void anIdentityServiceTokenIsAccepted() throws Exception {
        assertThat(decoder.decode(identityToken(key)).getSubject()).isEqualTo(TestTokens.id(42).toString());
    }

    @Test
    void aP2TokenIsStillAcceptedAlongsideIdentityKeys() {
        assertThat(decoder.decode(TestTokens.trainer(5)).getSubject()).isEqualTo(TestTokens.id(5).toString());
    }

    @Test
    void aTokenSignedWithAnUnknownKeyIsRejected() throws Exception {
        String forged = identityToken(new RSAKeyGenerator(2048).keyID("identity").generate());

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenWhoseSubjectIsNotAUserUuidIsRejected() {
        assertThatThrownBy(() -> decoder.decode(TestTokens.numericSubject(7)))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("user UUID");
    }

    @Test
    void aMalformedTokenIsRejected() {
        assertThatThrownBy(() -> decoder.decode("not-a-token")).isInstanceOf(BadJwtException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"HS256", "HS384", "HS512"})
    void anIdentityServiceTokenSignedWithTheSharedSecretIsAccepted(String algorithm) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.parse(algorithm)), claims().build());
        jwt.sign(new MACSigner(TestTokens.SECRET.getBytes(StandardCharsets.UTF_8)));

        assertThat(withoutIdentityKeys().decode(jwt.serialize()).getSubject()).isEqualTo(TestTokens.id(42).toString());
    }

    @Test
    void aSharedSecretTokenFromAnotherIssuerIsRejected() throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), claims().issuer("someone-else").build());
        jwt.sign(new MACSigner(TestTokens.SECRET.getBytes(StandardCharsets.UTF_8)));

        assertThatThrownBy(() -> withoutIdentityKeys().decode(jwt.serialize())).isInstanceOf(JwtException.class);
    }

    @Test
    void anIdentityKeyTokenIsRejectedWhenNoKeysAreConfigured() throws Exception {
        assertThatThrownBy(() -> withoutIdentityKeys().decode(identityToken(key)))
                .isInstanceOf(BadJwtException.class)
                .hasMessageContaining("Unsupported");
    }

    @Test
    void anUnsignedTokenIsRejected() {
        String unsigned = new PlainJWT(claims().build()).serialize();

        assertThatThrownBy(() -> decoder.decode(unsigned)).isInstanceOf(BadJwtException.class);
    }

    private static JwtDecoder withoutIdentityKeys() {
        return new TokenConfig().jwtDecoder(TestTokens.SECRET, "p2-lms", "");
    }

    private static JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder()
                .subject(TestTokens.id(42).toString())
                .claim("email", "learner@lms.test")
                .claim("roles", List.of("LEARNER"))
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(900)));
    }

    private static String identityToken(RSAKey signingKey) throws Exception {
        JWTClaimsSet claims = claims().build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("identity").build(), claims);
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
