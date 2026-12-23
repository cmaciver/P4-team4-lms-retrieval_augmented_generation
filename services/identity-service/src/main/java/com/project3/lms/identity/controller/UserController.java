package com.project3.lms.identity.controller;

import com.project3.lms.identity.dto.request.ChangePasswordRequest;
import com.project3.lms.identity.dto.request.UpdateProfileRequest;
import com.project3.lms.identity.dto.response.UserProfileResponse;
import com.project3.lms.identity.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> me() {
        return ResponseEntity.ok(userService.getById(currentUserId()));
    }

    @PutMapping("/me")
    public ResponseEntity<UserProfileResponse> updateMe(@Valid @RequestBody UpdateProfileRequest req) {
        return ResponseEntity.ok(userService.updateProfile(currentUserId(), req));
    }

    @PatchMapping("/me/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        userService.changePassword(currentUserId(), req);
        return ResponseEntity.noContent().build();
    }

    // maybe swap to just BadCredentials exception?
    private UUID currentUserId() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()
                || "anonymousUser".equals(auth.getName())) {
            throw new AuthenticationCredentialsNotFoundException("Unauthenticated");
        }
        return UUID.fromString(auth.getName());
    }
}