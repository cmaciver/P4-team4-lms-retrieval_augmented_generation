package com.project3.lms.identity.service;

import com.project3.lms.identity.domain.*;
import com.project3.lms.identity.dto.request.LoginRequest;
import com.project3.lms.identity.dto.request.RegisterRequest;
import com.project3.lms.identity.dto.response.AuthResponse;
import com.project3.lms.identity.dto.response.UserProfileResponse;
import com.project3.lms.identity.event.KafkaEventPublisher;
import com.project3.lms.identity.event.UserCreatedEvent;
import com.project3.lms.identity.exception.BadCredentialsException;
import com.project3.lms.identity.exception.AccountLockedException;
import com.project3.lms.identity.exception.EmailAlreadyExistsException;
import com.project3.lms.identity.exception.InvalidTokenException;
import com.project3.lms.identity.repository.RefreshTokenRepository;
import com.project3.lms.identity.repository.RoleRepository;
import com.project3.lms.identity.repository.UserRepository;
import com.project3.lms.identity.security.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock KafkaEventPublisher eventPublisher;
    @Mock RefreshTokenRepository refreshTokenRepository;

    @InjectMocks AuthService authService;

    private Role learnerRole;

    @BeforeEach
    void setUp() {
        learnerRole = Role.builder()
                .id(UUID.randomUUID())
                .name(Role.RoleName.LEARNER)
                .build();
    }

    @Test
    void register_shouldCreateUserAndPublishEvent() {
        RegisterRequest req = new RegisterRequest("alice@example.com", "password123",
                "Alice", Role.RoleName.LEARNER);

        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(roleRepository.findByName(Role.RoleName.LEARNER)).thenReturn(Optional.of(learnerRole));
        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(UUID.randomUUID());
            return u;
        });

        UserProfileResponse result = authService.register(req);

        assertThat(result.getEmail()).isEqualTo("alice@example.com");
        assertThat(result.getFullName()).isEqualTo("Alice");
        assertThat(result.getRoles()).containsExactly(Role.RoleName.LEARNER);
        assertThat(result.isActive()).isTrue();

        ArgumentCaptor<UserCreatedEvent> captor = ArgumentCaptor.forClass(UserCreatedEvent.class);
        verify(eventPublisher).publishUserCreated(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("alice@example.com");
    }

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    private static void logInAs(String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("caller", null, "ROLE_" + role));
    }

    private void acceptNewUsersWithRole(Role.RoleName name) {
        when(roleRepository.findByName(name))
                .thenReturn(Optional.of(Role.builder().id(UUID.randomUUID()).name(name).build()));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(UUID.randomUUID());
            return u;
        });
    }

    @Test
    void register_onlyAdminsCreateTrainersAndAdmins() {
        for (Role.RoleName role : new Role.RoleName[]{Role.RoleName.TRAINER, Role.RoleName.ADMIN}) {
            RegisterRequest req = new RegisterRequest("tom@example.com", "password123", "Tom", role);

            SecurityContextHolder.clearContext();
            assertThatThrownBy(() -> authService.register(req)).isInstanceOf(AccessDeniedException.class);
            logInAs("TRAINER");
            assertThatThrownBy(() -> authService.register(req)).isInstanceOf(AccessDeniedException.class);
        }
        verify(userRepository, never()).save(any());
    }

    @Test
    void register_adminCanCreateTrainer() {
        logInAs("ADMIN");
        acceptNewUsersWithRole(Role.RoleName.TRAINER);

        UserProfileResponse result = authService.register(
                new RegisterRequest("tom@example.com", "password123", "Tom", Role.RoleName.TRAINER));

        assertThat(result.getRoles()).containsExactly(Role.RoleName.TRAINER);
    }

    @Test
    void firstAdmin_isCreatedOnlyWhenThereIsNone() {
        when(userRepository.existsByUserRoles_Role_Name(Role.RoleName.ADMIN)).thenReturn(false, true);
        acceptNewUsersWithRole(Role.RoleName.ADMIN);

        assertThat(authService.createFirstAdmin("admin@example.com", "password123")).isTrue();
        assertThat(authService.createFirstAdmin("admin@example.com", "password123")).isFalse();
        verify(eventPublisher, times(1)).publishUserCreated(any());
    }

    @Test
    void register_shouldRejectDuplicateEmail() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);
        RegisterRequest req = new RegisterRequest("alice@example.com", "password123",
                "Alice", Role.RoleName.LEARNER);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(EmailAlreadyExistsException.class);
        verify(userRepository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void login_shouldReturnTokenForValidCredentials() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .id(userId)
                .email("alice@example.com")
                .passwordHash("hashed")
                .fullName("Alice")
                .status(User.UserStatus.ACTIVE)
                .build();
        Role role = learnerRole;
        UserRole ur = UserRole.builder()
                .id(new UserRole.UserRoleId(userId, role.getId()))
                .user(user).role(role).build();
        user.getUserRoles().add(ur);

        when(userRepository.lockByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt-token");
        when(jwtService.getExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new LoginRequest("alice@example.com", "password123"));

        assertThat(response.getAccessToken()).isEqualTo("jwt-token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getUser().getEmail()).isEqualTo("alice@example.com");
        assertThat(response.getUser().getRoles()).containsExactly(Role.RoleName.LEARNER);
    }

    @Test
    void login_shouldRejectWrongPassword() {
        User user = User.builder().email("alice@example.com").passwordHash("hashed")
                .status(User.UserStatus.ACTIVE).build();
        when(userRepository.lockByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice@example.com", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void login_shouldRejectUnknownEmail() {
        when(userRepository.lockByEmail("nobody@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "x")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void login_shouldRejectInactiveAccount() {
        User user = User.builder().email("alice@example.com").passwordHash("hashed")
                .status(User.UserStatus.INACTIVE).build();
        when(userRepository.lockByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("pw", "hashed")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice@example.com", "pw")))
                .isInstanceOf(org.springframework.security.authentication.DisabledException.class);
    }

    private User activeLearner() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).email("alice@example.com").passwordHash("hashed")
                .fullName("Alice").status(User.UserStatus.ACTIVE).build();
        user.getUserRoles().add(UserRole.builder()
                .id(new UserRole.UserRoleId(userId, learnerRole.getId())).user(user).role(learnerRole).build());
        return user;
    }

    @Test
    void login_shouldAlsoIssueARefreshToken() {
        User user = activeLearner();
        when(userRepository.lockByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt-token");

        AuthResponse response = authService.login(new LoginRequest("alice@example.com", "password123"));

        assertThat(response.getRefreshToken()).hasSizeGreaterThan(30);
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(AuthService.hash(response.getRefreshToken()));
        assertThat(saved.getValue().getExpiresAt()).isAfter(Instant.now().plus(6, ChronoUnit.DAYS));
    }

    @Test
    void login_fiveWrongPasswordsLockTheAccount() {
        User user = activeLearner();
        when(userRepository.lockByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.login(new LoginRequest("alice@example.com", "wrong")))
                    .isInstanceOf(BadCredentialsException.class);
        }

        assertThat(user.getLockedUntil()).isAfter(Instant.now().plus(14, ChronoUnit.MINUTES));
        assertThatThrownBy(() -> authService.login(new LoginRequest("alice@example.com", "password123")))
                .isInstanceOf(AccountLockedException.class);
    }

    @Test
    void login_aGoodPasswordClearsEarlierFailures() {
        User user = activeLearner();
        user.setFailedLogins(3);
        user.setLockedUntil(Instant.now().minusSeconds(1));
        when(userRepository.lockByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt-token");

        authService.login(new LoginRequest("alice@example.com", "password123"));

        assertThat(user.getFailedLogins()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void refresh_rotatesTheToken() {
        User user = activeLearner();
        RefreshToken old = RefreshToken.builder().user(user).tokenHash(AuthService.hash("old-token"))
                .expiresAt(Instant.now().plus(1, ChronoUnit.DAYS)).build();
        when(refreshTokenRepository.findByTokenHash(AuthService.hash("old-token"))).thenReturn(Optional.of(old));
        when(jwtService.generateToken(user)).thenReturn("new-jwt");
        when(refreshTokenRepository.revoke(any())).thenReturn(1);

        AuthResponse response = authService.refresh("old-token");

        assertThat(response.getAccessToken()).isEqualTo("new-jwt");
        assertThat(response.getRefreshToken()).isNotEqualTo("old-token");
        assertThat(old.isRevoked()).isTrue();
    }

    @Test
    void refresh_refusesATokenThatAnotherRequestJustUsed() {
        RefreshToken token = RefreshToken.builder().user(activeLearner()).tokenHash(AuthService.hash("raced"))
                .expiresAt(Instant.now().plus(1, ChronoUnit.DAYS)).build();
        when(refreshTokenRepository.findByTokenHash(AuthService.hash("raced"))).thenReturn(Optional.of(token));
        when(refreshTokenRepository.revoke(any())).thenReturn(0);

        assertThatThrownBy(() -> authService.refresh("raced")).isInstanceOf(InvalidTokenException.class);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refresh_refusesUnknownRevokedExpiredOrInactive() {
        User user = activeLearner();
        RefreshToken revoked = RefreshToken.builder().user(user).tokenHash("r")
                .expiresAt(Instant.now().plus(1, ChronoUnit.DAYS)).revoked(true).build();
        RefreshToken expired = RefreshToken.builder().user(user).tokenHash("e")
                .expiresAt(Instant.now().minusSeconds(1)).build();
        User inactive = activeLearner();
        inactive.setStatus(User.UserStatus.INACTIVE);
        RefreshToken ofInactive = RefreshToken.builder().user(inactive).tokenHash("i")
                .expiresAt(Instant.now().plus(1, ChronoUnit.DAYS)).build();
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());
        when(refreshTokenRepository.findByTokenHash(AuthService.hash("revoked"))).thenReturn(Optional.of(revoked));
        when(refreshTokenRepository.findByTokenHash(AuthService.hash("expired"))).thenReturn(Optional.of(expired));
        when(refreshTokenRepository.findByTokenHash(AuthService.hash("inactive"))).thenReturn(Optional.of(ofInactive));

        for (String token : new String[] {"unknown", "revoked", "expired", "inactive"}) {
            assertThatThrownBy(() -> authService.refresh(token)).isInstanceOf(InvalidTokenException.class);
        }
    }
}
