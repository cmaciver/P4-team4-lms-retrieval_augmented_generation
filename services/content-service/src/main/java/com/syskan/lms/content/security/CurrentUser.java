package com.syskan.lms.content.security;

import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Who is calling, read from the login token: sub = the user's UUID (from identity-service),
 * roles = ["LEARNER" | "TRAINER" | "ADMIN"]. Tokens whose sub is not a UUID are rejected
 * earlier, in TokenConfig.
 */
public record CurrentUser(UUID id, List<String> roles) {

    /** Not logged in: no id, no roles. */
    public static final CurrentUser ANONYMOUS = new CurrentUser(null, List.of());

    public static CurrentUser from(Jwt jwt) {
        if (jwt == null) {
            return ANONYMOUS;
        }
        List<String> roles = jwt.getClaimAsStringList("roles");
        return new CurrentUser(UUID.fromString(jwt.getSubject()), roles == null ? List.of() : roles);
    }

    public boolean loggedIn() {
        return id != null;
    }

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }
}
