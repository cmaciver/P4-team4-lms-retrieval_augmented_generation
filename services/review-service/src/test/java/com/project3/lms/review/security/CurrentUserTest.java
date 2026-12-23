package com.project3.lms.review.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import com.project3.lms.review.TestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class CurrentUserTest {

    @Test
    void aTokenWithoutRolesIsNotAnAdmin() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject(TestTokens.id(5).toString()).claim("email", "a@lms.test").build();

        CurrentUser user = CurrentUser.from(jwt);

        assertThat(user.isAdmin()).isFalse();
        assertThat(user.name()).isEqualTo("a@lms.test");
    }

    @Test
    void noTokenMeansAnonymous() {
        assertThat(CurrentUser.from(null).id()).isEqualTo(new UUID(0, 0));
    }
}
