package com.project3.lms.identity.exception;

import com.project3.lms.identity.domain.Role;

public class RoleAlreadyAssignedException extends RuntimeException {
    public RoleAlreadyAssignedException(Role.RoleName role) {
        super("Role already assigned: " + role);
    }
}