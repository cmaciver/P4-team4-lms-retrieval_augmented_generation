package com.syskan.lms.content.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class SecurityUnitTest {

    @Test
    void noTokenMeansAnonymous() {
        assertThat(CurrentUser.from(null)).isSameAs(CurrentUser.ANONYMOUS);
        assertThat(CurrentUser.ANONYMOUS.isAdmin()).isFalse();
        assertThat(CurrentUser.ANONYMOUS.loggedIn()).isFalse();
    }

    @Test
    void tokenWithoutRolesHasNoRoles() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject("3f2a9c1e-0000-4000-8000-000000000042")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();

        CurrentUser user = CurrentUser.from(jwt);

        assertThat(user.id()).hasToString("3f2a9c1e-0000-4000-8000-000000000042");
        assertThat(user.loggedIn()).isTrue();
        assertThat(user.roles()).isEmpty();
    }
}
