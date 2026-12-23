package com.project3.lms.review.security;

import java.util.List;
import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

public record CurrentUser(UUID id, String name, List<String> roles) {

    static final CurrentUser ANONYMOUS = new CurrentUser(new UUID(0, 0), null, List.of());

    public static CurrentUser from(Jwt jwt) {
        if (jwt == null) {
            return ANONYMOUS;
        }
        String name = jwt.getClaimAsString("name");
        List<String> roles = jwt.getClaimAsStringList("roles");
        return new CurrentUser(
                UUID.fromString(jwt.getSubject()),
                name != null ? name : jwt.getClaimAsString("email"),
                roles == null ? List.of() : roles);
    }

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }
}
