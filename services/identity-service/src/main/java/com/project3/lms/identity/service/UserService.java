package com.project3.lms.identity.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.project3.lms.identity.domain.*;
import com.project3.lms.identity.dto.request.*;
import com.project3.lms.identity.dto.response.PageResponse;
import com.project3.lms.identity.dto.response.UserProfileResponse;
import com.project3.lms.identity.dto.response.UserSummary;
import com.project3.lms.identity.event.KafkaEventPublisher;
import com.project3.lms.identity.event.UserStatusChangedEvent;
import com.project3.lms.identity.exception.*;
import com.project3.lms.identity.repository.RoleRepository;
import com.project3.lms.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final Logger audit = LoggerFactory.getLogger("AUDIT");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final KafkaEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public UserProfileResponse getById(UUID id) {
        return UserProfileResponse.from(userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id)));
    }

    @Transactional
    public UserProfileResponse updateProfile(UUID id, UpdateProfileRequest req) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));

        if (req.getEmail() != null && !req.getEmail().equals(user.getEmail())) {
            if (userRepository.existsByEmail(req.getEmail())) {
                throw new EmailAlreadyExistsException(req.getEmail());
            }
            user.setEmail(req.getEmail());
        }
        if (req.getFullName() != null && !req.getFullName().isBlank()) {
            user.setFullName(req.getFullName());
        }
        return UserProfileResponse.from(userRepository.save(user));
    }

    @Transactional
    public void changePassword(UUID id, ChangePasswordRequest req) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
        if (!passwordEncoder.matches(req.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException();
        }
        if (req.getNewPassword().length() < 8) {
            throw new InvalidOperationException("Password too weak");
        }
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public PageResponse<UserSummary> listUsers(Role.RoleName role, Boolean isActive, Pageable pageable) {
        Specification<User> spec = (root, q, cb) -> cb.conjunction();
        if (isActive != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("status"),
                    isActive ? User.UserStatus.ACTIVE : User.UserStatus.INACTIVE));
        }
        if (role != null) {
            spec = spec.and((root, q, cb) -> {
                var join = root.join("userRoles").join("role");
                return cb.equal(join.get("name"), role);
            });
        }
        Page<UserSummary> page = userRepository.findAll(spec, pageable).map(UserSummary::from);
        return PageResponse.from(page);
    }

    @Transactional
    public UserSummary assignRole(UUID id, Role.RoleName roleName) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
        boolean already = user.getUserRoles().stream()
                .anyMatch(ur -> ur.getRole().getName() == roleName);
        if (already) throw new RoleAlreadyAssignedException(roleName);

        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new IllegalStateException("Role missing: " + roleName));
        UserRole ur = UserRole.builder()
                .id(new UserRole.UserRoleId(user.getId(), role.getId()))
                .user(user)
                .role(role)
                .build();
        user.getUserRoles().add(ur);
        UserSummary summary = UserSummary.from(userRepository.save(user));
        eventPublisher.publishUserRolesChanged(user.getId(), summary.getRoles());
        audit.info("ROLE_ASSIGNED userId={} role={}", user.getId(), roleName);
        return summary;
    }

    @Transactional
    public UserSummary removeRole(UUID id, Role.RoleName roleName, UUID actorId) {
        if (id.equals(actorId) && roleName == Role.RoleName.ADMIN) {
            throw new InvalidOperationException("Cannot remove your own admin role");
        }
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
        UserRole held = user.getUserRoles().stream()
                .filter(ur -> ur.getRole().getName() == roleName)
                .findFirst()
                .orElseThrow(() -> new InvalidOperationException("User does not have the " + roleName + " role"));
        if (user.getUserRoles().size() == 1) {
            throw new InvalidOperationException("A user must keep at least one role");
        }
        user.getUserRoles().remove(held);
        UserSummary summary = UserSummary.from(userRepository.save(user));
        eventPublisher.publishUserRolesChanged(user.getId(), summary.getRoles());
        audit.info("ROLE_REMOVED userId={} role={} by={}", user.getId(), roleName, actorId);
        return summary;
    }

    @Transactional
    public UserSummary changeStatus(UUID targetId, boolean isActive, UUID actorId) {
        if (targetId.equals(actorId)) {
            throw new InvalidOperationException("Cannot change your own status");
        }
        User user = userRepository.findById(targetId)
                .orElseThrow(() -> new UserNotFoundException(targetId));
        user.setStatus(isActive ? User.UserStatus.ACTIVE : User.UserStatus.INACTIVE);
        userRepository.save(user);
        audit.info("ACCOUNT_STATUS_CHANGED userId={} active={} by={}", user.getId(), isActive, actorId);

        eventPublisher.publishUserStatusChanged(UserStatusChangedEvent.builder()
                .userId(user.getId())
                .isActive(isActive)
                .occurredAt(Instant.now())
                .build());

        return UserSummary.from(user);
    }
}