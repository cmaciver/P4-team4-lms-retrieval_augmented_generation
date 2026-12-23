package com.project3.lms.identity.service;

import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.domain.User;
import com.project3.lms.identity.event.KafkaEventPublisher;
import com.project3.lms.identity.repository.RoleRepository;
import com.project3.lms.identity.repository.UserRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserFiltersTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock KafkaEventPublisher eventPublisher;

    @InjectMocks UserService userService;

    @Test
    @SuppressWarnings("unchecked")
    void filtersByStatusAndRole() {
        when(userRepository.findAll(any(Specification.class), any(PageRequest.class))).thenReturn(Page.empty());

        userService.listUsers(Role.RoleName.TRAINER, false, PageRequest.of(0, 10));

        ArgumentCaptor<Specification<User>> spec = ArgumentCaptor.forClass(Specification.class);
        verify(userRepository).findAll(spec.capture(), any(PageRequest.class));
        Root<User> root = mock(Root.class, Answers.RETURNS_DEEP_STUBS);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Join<Object, Object> roleJoin = mock(Join.class, Answers.RETURNS_DEEP_STUBS);
        when(root.join("userRoles").join("role")).thenReturn(roleJoin);

        spec.getValue().toPredicate(root, mock(CriteriaQuery.class), cb);

        verify(cb).equal(root.get("status"), User.UserStatus.INACTIVE);
        verify(cb).equal(roleJoin.get("name"), Role.RoleName.TRAINER);
    }

    @Test
    @SuppressWarnings("unchecked")
    void filtersActiveUsersOnly() {
        when(userRepository.findAll(any(Specification.class), any(PageRequest.class))).thenReturn(Page.empty());

        userService.listUsers(null, true, PageRequest.of(0, 10));

        ArgumentCaptor<Specification<User>> spec = ArgumentCaptor.forClass(Specification.class);
        verify(userRepository).findAll(spec.capture(), any(PageRequest.class));
        Root<User> root = mock(Root.class, Answers.RETURNS_DEEP_STUBS);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);

        spec.getValue().toPredicate(root, mock(CriteriaQuery.class), cb);

        verify(cb).equal(root.get("status"), User.UserStatus.ACTIVE);
    }

    @Test
    void aMissingRoleRowIsAnError() {
        User user = User.builder().id(java.util.UUID.randomUUID()).status(User.UserStatus.ACTIVE).build();
        Role learner = Role.builder().id(java.util.UUID.randomUUID()).name(Role.RoleName.LEARNER).build();
        user.getUserRoles().add(com.project3.lms.identity.domain.UserRole.builder()
                .id(new com.project3.lms.identity.domain.UserRole.UserRoleId(user.getId(), learner.getId()))
                .user(user).role(learner).build());
        when(userRepository.findById(user.getId())).thenReturn(java.util.Optional.of(user));
        when(roleRepository.findByName(Role.RoleName.TRAINER)).thenReturn(java.util.Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> userService.assignRole(user.getId(), Role.RoleName.TRAINER))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aBlankNameKeepsTheOldOne() {
        User user = User.builder().id(java.util.UUID.randomUUID()).fullName("Ann").email("a@b.c")
                .status(User.UserStatus.INACTIVE).build();
        when(userRepository.findById(user.getId())).thenReturn(java.util.Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        userService.updateProfile(user.getId(), new com.project3.lms.identity.dto.request.UpdateProfileRequest(null, null));
        var profile = userService.updateProfile(user.getId(),
                new com.project3.lms.identity.dto.request.UpdateProfileRequest(" ", null));

        org.assertj.core.api.Assertions.assertThat(profile.getFullName()).isEqualTo("Ann");
        org.assertj.core.api.Assertions.assertThat(profile.isActive()).isFalse();
    }
}
