package com.project3.lms.security;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** The caller's id: the token's "sub", which is the user's UUID from identity-service. */
@Component
public class AuthenticatedUser {

    public UUID getUserId(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new IllegalStateException(
                    "JWT subject must be a user UUID"
            );
        }
    }
}
