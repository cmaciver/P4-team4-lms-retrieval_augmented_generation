package com.project3.lms.identity.security;

import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.domain.User;
import com.project3.lms.identity.domain.UserRole;
import com.project3.lms.identity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomUserDetailsServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final CustomUserDetailsService service = new CustomUserDetailsService(users);

    private User user(User.UserStatus status) {
        UUID id = UUID.randomUUID();
        Role trainer = Role.builder().id(UUID.randomUUID()).name(Role.RoleName.TRAINER).build();
        User user = User.builder().id(id).email("t@lms.test").passwordHash("hash").status(status).build();
        user.getUserRoles().add(UserRole.builder().id(new UserRole.UserRoleId(id, trainer.getId()))
                .user(user).role(trainer).build());
        return user;
    }

    @Test
    void loadsByEmailWithRoles() {
        User user = user(User.UserStatus.ACTIVE);
        when(users.findByEmail("t@lms.test")).thenReturn(Optional.of(user));

        UserDetails details = service.loadUserByUsername("t@lms.test");

        assertThat(details.getUsername()).isEqualTo(user.getId().toString());
        assertThat(details.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_TRAINER");
        assertThat(details.isEnabled()).isTrue();
    }

    @Test
    void anInactiveUserIsDisabled() {
        User user = user(User.UserStatus.INACTIVE);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));

        assertThat(service.loadUserById(user.getId()).isEnabled()).isFalse();
    }

    @Test
    void unknownUsersAreNotFound() {
        UUID id = UUID.randomUUID();
        when(users.findByEmail("x@lms.test")).thenReturn(Optional.empty());
        when(users.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("x@lms.test")).isInstanceOf(UsernameNotFoundException.class);
        assertThatThrownBy(() -> service.loadUserById(id)).isInstanceOf(UsernameNotFoundException.class);
    }
}
