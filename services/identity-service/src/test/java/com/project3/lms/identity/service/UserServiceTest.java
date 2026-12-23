package com.project3.lms.identity.service;

import com.project3.lms.identity.domain.*;
import com.project3.lms.identity.dto.request.ChangePasswordRequest;
import com.project3.lms.identity.dto.request.UpdateProfileRequest;
import com.project3.lms.identity.dto.response.PageResponse;
import com.project3.lms.identity.dto.response.UserSummary;
import com.project3.lms.identity.event.KafkaEventPublisher;
import com.project3.lms.identity.event.UserStatusChangedEvent;
import com.project3.lms.identity.exception.*;
import com.project3.lms.identity.repository.RoleRepository;
import com.project3.lms.identity.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock KafkaEventPublisher eventPublisher;

    @InjectMocks UserService userService;

    private User user;
    private Role learnerRole;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .id(UUID.randomUUID())
                .email("alice@example.com")
                .passwordHash("hashed")
                .fullName("Alice")
                .status(User.UserStatus.ACTIVE)
                .createdAt(Instant.parse("2026-01-01T00:00:00Z"))
                .updatedAt(Instant.parse("2026-01-01T00:00:00Z"))
                .build();
        learnerRole = Role.builder()
                .id(UUID.randomUUID())
                .name(Role.RoleName.LEARNER)
                .build();
    }

    // ------------------------------------------------------------------
    // getById
    // ------------------------------------------------------------------

    @Nested
    class GetById {

        @Test
        void shouldReturnProfile() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            var result = userService.getById(user.getId());

            assertThat(result.getUserId()).isEqualTo(user.getId());
            assertThat(result.getEmail()).isEqualTo("alice@example.com");
            assertThat(result.getFullName()).isEqualTo("Alice");
            assertThat(result.isActive()).isTrue();
            assertThat(result.getCreatedAt()).isEqualTo(user.getCreatedAt());
        }

        @Test
        void shouldThrowWhenMissing() {
            UUID id = UUID.randomUUID();
            when(userRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> userService.getById(id))
                    .isInstanceOf(UserNotFoundException.class)
                    .hasMessageContaining(id.toString());
        }
    }

    // ------------------------------------------------------------------
    // updateProfile
    // ------------------------------------------------------------------

    @Nested
    class UpdateProfile {

        @Test
        void shouldUpdateEmailAndFullName() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            // NOTE: constructor order is (fullName, email)
            var result = userService.updateProfile(user.getId(),
                    new UpdateProfileRequest("New Name", "new@example.com"));

            assertThat(result.getEmail()).isEqualTo("new@example.com");
            assertThat(result.getFullName()).isEqualTo("New Name");
            verify(userRepository).save(user);
        }

        @Test
        void shouldRejectDuplicateEmail() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

            assertThatThrownBy(() -> userService.updateProfile(user.getId(),
                    new UpdateProfileRequest("Any Name", "taken@example.com")))
                    .isInstanceOf(EmailAlreadyExistsException.class);

            verify(userRepository, never()).save(any());
        }

        @Test
        void shouldAllowSameEmailWithoutDuplicateCheck() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            // same email as current -> should NOT call existsByEmail
            var result = userService.updateProfile(user.getId(),
                    new UpdateProfileRequest("Alice Updated", "alice@example.com"));

            assertThat(result.getEmail()).isEqualTo("alice@example.com");
            assertThat(result.getFullName()).isEqualTo("Alice Updated");
            verify(userRepository, never()).existsByEmail(any());
        }

        @Test
        void shouldIgnoreBlankFullName() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            var result = userService.updateProfile(user.getId(),
                    new UpdateProfileRequest("   ", null));

            assertThat(result.getFullName()).isEqualTo("Alice");
        }

        @Test
        void shouldIgnoreNullEmail() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            var result = userService.updateProfile(user.getId(),
                    new UpdateProfileRequest("New Name", null));

            assertThat(result.getEmail()).isEqualTo("alice@example.com");
            assertThat(result.getFullName()).isEqualTo("New Name");
            verify(userRepository, never()).existsByEmail(any());
        }

        @Test
        void shouldThrowWhenUserMissing() {
            UUID id = UUID.randomUUID();
            when(userRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> userService.updateProfile(id,
                    new UpdateProfileRequest("Name", "x@example.com")))
                    .isInstanceOf(UserNotFoundException.class);
        }
    }

    // ------------------------------------------------------------------
    // changePassword
    // ------------------------------------------------------------------

    @Nested
    class ChangePassword {

        @Test
        void shouldUpdateWhenCurrentPasswordMatches() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("oldpass123", "hashed")).thenReturn(true);
            when(passwordEncoder.encode("newpass123")).thenReturn("newhash");

            userService.changePassword(user.getId(),
                    new ChangePasswordRequest("oldpass123", "newpass123"));

            verify(userRepository).save(user);
            assertThat(user.getPasswordHash()).isEqualTo("newhash");
        }

        @Test
        void shouldRejectWrongCurrentPassword() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

            assertThatThrownBy(() -> userService.changePassword(user.getId(),
                    new ChangePasswordRequest("wrong", "newpass123")))
                    .isInstanceOf(BadCredentialsException.class);

            verify(userRepository, never()).save(any());
        }

        @Test
        void shouldRejectShortNewPassword() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(passwordEncoder.matches("oldpass123", "hashed")).thenReturn(true);

            assertThatThrownBy(() -> userService.changePassword(user.getId(),
                    new ChangePasswordRequest("oldpass123", "short")))
                    .isInstanceOf(InvalidOperationException.class)
                    .hasMessageContaining("weak");

            verify(userRepository, never()).save(any());
        }

        @Test
        void shouldThrowWhenUserMissing() {
            UUID id = UUID.randomUUID();
            when(userRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> userService.changePassword(id,
                    new ChangePasswordRequest("x", "newpass123")))
                    .isInstanceOf(UserNotFoundException.class);
        }
    }

    // ------------------------------------------------------------------
    // listUsers
    // ------------------------------------------------------------------

    @Nested
    class ListUsers {

        @Test
        void shouldReturnAllUsersWithNoFilters() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<User> page = new PageImpl<>(List.of(user), pageable, 1);
            when(userRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(page);

            PageResponse<UserSummary> result = userService.listUsers(null, null, pageable);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).getEmail()).isEqualTo("alice@example.com");
            assertThat(result.getPage()).isZero();
            assertThat(result.getTotalElements()).isEqualTo(1);
            assertThat(result.isLast()).isTrue();
        }

        @Test
        void shouldFilterByActiveStatus() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<User> page = new PageImpl<>(List.of(user), pageable, 1);
            when(userRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(page);

            PageResponse<UserSummary> result = userService.listUsers(null, true, pageable);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).isActive()).isTrue();
        }

        @Test
        void shouldFilterByInactiveStatus() {
            User inactive = User.builder()
                    .id(UUID.randomUUID()).email("bob@example.com")
                    .passwordHash("h").fullName("Bob")
                    .status(User.UserStatus.INACTIVE)
                    .createdAt(Instant.now()).updatedAt(Instant.now())
                    .build();
            Pageable pageable = PageRequest.of(0, 20);
            Page<User> page = new PageImpl<>(List.of(inactive), pageable, 1);
            when(userRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(page);

            PageResponse<UserSummary> result = userService.listUsers(null, false, pageable);

            assertThat(result.getContent()).hasSize(1);
            assertThat(result.getContent().get(0).isActive()).isFalse();
        }

        @Test
        void shouldFilterByRole() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<User> page = new PageImpl<>(List.of(user), pageable, 1);
            when(userRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(page);

            PageResponse<UserSummary> result =
                    userService.listUsers(Role.RoleName.LEARNER, null, pageable);

            assertThat(result.getContent()).hasSize(1);
            verify(userRepository).findAll(any(Specification.class), eq(pageable));
        }

        @Test
        void shouldApplyBothFilters() {
            Pageable pageable = PageRequest.of(0, 20);
            Page<User> page = new PageImpl<>(List.of(user), pageable, 1);
            when(userRepository.findAll(any(Specification.class), eq(pageable)))
                    .thenReturn(page);

            PageResponse<UserSummary> result =
                    userService.listUsers(Role.RoleName.ADMIN, true, pageable);

            assertThat(result.getContent()).hasSize(1);
            verify(userRepository).findAll(any(Specification.class), eq(pageable));
        }
    }

    // ------------------------------------------------------------------
    // assignRole
    // ------------------------------------------------------------------

    @Nested
    class AssignRole {

        @Test
        void shouldAssignNewRole() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(roleRepository.findByName(Role.RoleName.LEARNER))
                    .thenReturn(Optional.of(learnerRole));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            UserSummary result = userService.assignRole(user.getId(), Role.RoleName.LEARNER);

            assertThat(result.getRoles()).contains(Role.RoleName.LEARNER);
            verify(userRepository).save(user);
        }

        @Test
        void shouldRejectDuplicateRole() {
            user.getUserRoles().add(UserRole.builder()
                    .id(new UserRole.UserRoleId(user.getId(), learnerRole.getId()))
                    .user(user).role(learnerRole).build());
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> userService.assignRole(user.getId(), Role.RoleName.LEARNER))
                    .isInstanceOf(RoleAlreadyAssignedException.class);

            verify(roleRepository, never()).findByName(any());
            verify(userRepository, never()).save(any());
        }

        @Test
        void shouldThrowWhenUserMissing() {
            UUID id = UUID.randomUUID();
            when(userRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> userService.assignRole(id, Role.RoleName.TRAINER))
                    .isInstanceOf(UserNotFoundException.class);
        }

        @Test
        void shouldThrowWhenRoleMissingFromDb() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(roleRepository.findByName(Role.RoleName.ADMIN)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> userService.assignRole(user.getId(), Role.RoleName.ADMIN))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Role missing");
        }
    }

    @Nested
    class RemoveRole {

        private Role trainerRole;

        @BeforeEach
        void giveAliceTwoRoles() {
            trainerRole = Role.builder().id(UUID.randomUUID()).name(Role.RoleName.TRAINER).build();
            for (Role role : List.of(learnerRole, trainerRole)) {
                user.getUserRoles().add(UserRole.builder()
                        .id(new UserRole.UserRoleId(user.getId(), role.getId()))
                        .user(user).role(role).build());
            }
        }

        @Test
        void removesTheRoleAndKeepsTheRest() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            UserSummary result = userService.removeRole(user.getId(), Role.RoleName.TRAINER, UUID.randomUUID());

            assertThat(result.getRoles()).containsExactly(Role.RoleName.LEARNER);
            verify(eventPublisher).publishUserRolesChanged(user.getId(), Set.of(Role.RoleName.LEARNER));
        }

        @Test
        void refusesARoleTheUserDoesNotHave() {
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> userService.removeRole(user.getId(), Role.RoleName.ADMIN, UUID.randomUUID()))
                    .isInstanceOf(InvalidOperationException.class)
                    .hasMessageContaining("does not have");
            verify(userRepository, never()).save(any());
        }

        @Test
        void refusesToRemoveTheLastRole() {
            user.getUserRoles().removeIf(ur -> ur.getRole() == trainerRole);
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> userService.removeRole(user.getId(), Role.RoleName.LEARNER, UUID.randomUUID()))
                    .isInstanceOf(InvalidOperationException.class)
                    .hasMessageContaining("at least one role");
            verify(userRepository, never()).save(any());
        }

        @Test
        void refusesAnAdminRemovingTheirOwnAdminRole() {
            assertThatThrownBy(() -> userService.removeRole(user.getId(), Role.RoleName.ADMIN, user.getId()))
                    .isInstanceOf(InvalidOperationException.class)
                    .hasMessageContaining("your own admin role");
            verify(userRepository, never()).findById(any());
        }

        @Test
        void refusesAMissingUser() {
            UUID id = UUID.randomUUID();
            when(userRepository.findById(id)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> userService.removeRole(id, Role.RoleName.TRAINER, UUID.randomUUID()))
                    .isInstanceOf(UserNotFoundException.class);
        }
    }

    // ------------------------------------------------------------------
    // changeStatus
    // ------------------------------------------------------------------

    @Nested
    class ChangeStatus {

        @Test
        void shouldRejectSelfChange() {
            assertThatThrownBy(() -> userService.changeStatus(user.getId(), false, user.getId()))
                    .isInstanceOf(InvalidOperationException.class)
                    .hasMessageContaining("own status");

            verify(userRepository, never()).findById(any());
            verifyNoInteractions(eventPublisher);
        }

        @Test
        void shouldDeactivateAndPublishEvent() {
            UUID actorId = UUID.randomUUID();
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            UserSummary result = userService.changeStatus(user.getId(), false, actorId);

            assertThat(result.isActive()).isFalse();
            ArgumentCaptor<UserStatusChangedEvent> captor =
                    ArgumentCaptor.forClass(UserStatusChangedEvent.class);
            verify(eventPublisher).publishUserStatusChanged(captor.capture());
            assertThat(captor.getValue().getUserId()).isEqualTo(user.getId());
            assertThat(captor.getValue().isActive()).isFalse();
        }

        @Test
        void shouldActivateAndPublishEvent() {
            UUID actorId = UUID.randomUUID();
            user.setStatus(User.UserStatus.INACTIVE);
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

            UserSummary result = userService.changeStatus(user.getId(), true, actorId);

            assertThat(result.isActive()).isTrue();
            ArgumentCaptor<UserStatusChangedEvent> captor =
                    ArgumentCaptor.forClass(UserStatusChangedEvent.class);
            verify(eventPublisher).publishUserStatusChanged(captor.capture());
            assertThat(captor.getValue().isActive()).isTrue();
        }

        @Test
        void shouldThrowWhenTargetMissing() {
            UUID targetId = UUID.randomUUID();
            UUID actorId = UUID.randomUUID();
            when(userRepository.findById(targetId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> userService.changeStatus(targetId, false, actorId))
                    .isInstanceOf(UserNotFoundException.class);

            verifyNoInteractions(eventPublisher);
        }
    }
}