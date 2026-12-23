package com.project3.lms.identity.controller;

import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.dto.request.AssignRoleRequest;
import com.project3.lms.identity.dto.request.ChangeStatusRequest;
import com.project3.lms.identity.dto.response.PageResponse;
import com.project3.lms.identity.dto.response.UserSummary;
import com.project3.lms.identity.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final UserService userService;

    @GetMapping
    public ResponseEntity<PageResponse<UserSummary>> list(
            @RequestParam(required = false) Role.RoleName role,
            @RequestParam(required = false) Boolean isActive,
            Pageable pageable) {
        return ResponseEntity.ok(userService.listUsers(role, isActive, pageable));
    }

    @PatchMapping("/{id}/roles")
    public ResponseEntity<UserSummary> assignRole(@PathVariable UUID id,
                                                  @Valid @RequestBody AssignRoleRequest req) {
        return ResponseEntity.ok(userService.assignRole(id, req.getRole()));
    }

    @DeleteMapping("/{id}/roles/{role}")
    public ResponseEntity<UserSummary> removeRole(@PathVariable UUID id, @PathVariable Role.RoleName role) {
        UUID actorId = UUID.fromString(SecurityContextHolder.getContext()
                .getAuthentication().getName());
        return ResponseEntity.ok(userService.removeRole(id, role, actorId));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<UserSummary> changeStatus(@PathVariable UUID id,
                                                    @Valid @RequestBody ChangeStatusRequest req) {
        UUID actorId = UUID.fromString(SecurityContextHolder.getContext()
                .getAuthentication().getName());
        return ResponseEntity.ok(userService.changeStatus(id, req.getIsActive(), actorId));
    }
}