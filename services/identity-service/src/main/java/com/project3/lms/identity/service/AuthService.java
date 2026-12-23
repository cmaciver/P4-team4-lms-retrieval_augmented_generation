package com.project3.lms.identity.service;

import com.project3.lms.identity.domain.RefreshToken;
import com.project3.lms.identity.exception.AccountLockedException;
import com.project3.lms.identity.exception.InvalidTokenException;
import com.project3.lms.identity.repository.RefreshTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import com.project3.lms.identity.domain.*;
import com.project3.lms.identity.dto.request.LoginRequest;
import com.project3.lms.identity.dto.request.RegisterRequest;
import com.project3.lms.identity.dto.response.AuthResponse;
import com.project3.lms.identity.dto.response.UserProfileResponse;
import com.project3.lms.identity.event.KafkaEventPublisher;
import com.project3.lms.identity.event.UserCreatedEvent;
import com.project3.lms.identity.exception.BadCredentialsException;
import com.project3.lms.identity.exception.EmailAlreadyExistsException;
import com.project3.lms.identity.repository.RoleRepository;
import com.project3.lms.identity.repository.UserRepository;
import com.project3.lms.identity.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final KafkaEventPublisher eventPublisher;
    private final RefreshTokenRepository refreshTokenRepository;

    private static final int MAX_FAILED_LOGINS = 5;
    private static final Duration LOCK_TIME = Duration.ofMinutes(15);
    private static final Duration REFRESH_LIFETIME = Duration.ofDays(7);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Transactional
    public UserProfileResponse register(RegisterRequest req) {
        // Anyone may sign up as a learner; only an admin may create trainer and admin accounts (as in P2)
        if (req.getRequestedRole() != Role.RoleName.LEARNER && !callerIsAdmin()) {
            throw new AccessDeniedException("Only an admin can create " + req.getRequestedRole() + " accounts.");
        }
        return create(req);
    }

    /** Creates the first admin, who then creates everyone else. Does nothing once an admin exists. */
    @Transactional
    public boolean createFirstAdmin(String email, String password) {
        if (userRepository.existsByUserRoles_Role_Name(Role.RoleName.ADMIN)) {
            return false;
        }
        create(new RegisterRequest(email, password, "Admin", Role.RoleName.ADMIN));
        return true;
    }

    private static boolean callerIsAdmin() {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        return caller != null && caller.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    private UserProfileResponse create(RegisterRequest req) {
        if (userRepository.existsByEmail(req.getEmail())) {
            throw new EmailAlreadyExistsException(req.getEmail());
        }
        Role role = roleRepository.findByName(req.getRequestedRole())
                .orElseThrow(() -> new IllegalStateException("Role missing: " + req.getRequestedRole()));

        User user = User.builder()
                .email(req.getEmail())
                .passwordHash(passwordEncoder.encode(req.getPassword()))
                .fullName(req.getFullName())
                .status(User.UserStatus.ACTIVE)
                .build();
        userRepository.save(user);

        UserRole userRole = UserRole.builder()
                .id(new UserRole.UserRoleId(user.getId(), role.getId()))
                .user(user)
                .role(role)
                .build();
        user.getUserRoles().add(userRole);
        userRepository.save(user);

        eventPublisher.publishUserCreated(UserCreatedEvent.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .roles(Set.of(role.getName()))
                .occurredAt(Instant.now())
                .build());

        return UserProfileResponse.from(user);
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AuthResponse login(LoginRequest req) {
        User user = userRepository.lockByEmail(req.getEmail())
                .orElseThrow(BadCredentialsException::new);
        Instant now = Instant.now();
        if (user.getLockedUntil() != null && now.isBefore(user.getLockedUntil())) {
            throw new AccountLockedException();
        }
        if (!passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            user.setFailedLogins(user.getFailedLogins() + 1);
            if (user.getFailedLogins() >= MAX_FAILED_LOGINS) {
                user.setFailedLogins(0);
                user.setLockedUntil(now.plus(LOCK_TIME));
            }
            userRepository.save(user);
            throw new BadCredentialsException();
        }
        if (user.getStatus() != User.UserStatus.ACTIVE) {
            throw new org.springframework.security.authentication.DisabledException("Account inactive");
        }
        user.setFailedLogins(0);
        user.setLockedUntil(null);
        return issueTokens(user);
    }

    @Transactional
    public AuthResponse refresh(String refreshToken) {
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash(refreshToken))
                .filter(token -> !token.isRevoked() && token.getExpiresAt().isAfter(Instant.now()))
                .filter(token -> token.getUser().getStatus() == User.UserStatus.ACTIVE)
                .orElseThrow(InvalidTokenException::new);
        if (refreshTokenRepository.revoke(stored.getId()) == 0) {
            throw new InvalidTokenException();
        }
        stored.setRevoked(true);
        return issueTokens(stored.getUser());
    }

    private AuthResponse issueTokens(User user) {
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .tokenHash(hash(refreshToken))
                .expiresAt(Instant.now().plus(REFRESH_LIFETIME))
                .build());

        Set<Role.RoleName> roles = user.getUserRoles().stream()
                .map(ur -> ur.getRole().getName())
                .collect(Collectors.toSet());

        return AuthResponse.builder()
                .accessToken(jwtService.generateToken(user))
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtService.getExpirationSeconds())
                .user(AuthResponse.UserInfo.builder()
                        .userId(user.getId())
                        .email(user.getEmail())
                        .roles(roles)
                        .build())
                .build();
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
