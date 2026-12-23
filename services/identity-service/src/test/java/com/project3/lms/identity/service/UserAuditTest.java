package com.project3.lms.identity.service;

import com.project3.lms.identity.domain.Role;
import com.project3.lms.identity.domain.User;
import com.project3.lms.identity.event.KafkaEventPublisher;
import com.project3.lms.identity.repository.RoleRepository;
import com.project3.lms.identity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class UserAuditTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock KafkaEventPublisher eventPublisher;

    @InjectMocks UserService userService;

    @Test
    void roleAndStatusChangesAreAudited(CapturedOutput output) {
        User user = User.builder().id(UUID.randomUUID()).email("a@b.c").fullName("A")
                .status(User.UserStatus.ACTIVE).build();
        Role trainer = Role.builder().id(UUID.randomUUID()).name(Role.RoleName.TRAINER).build();
        UUID admin = UUID.randomUUID();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(roleRepository.findByName(Role.RoleName.TRAINER)).thenReturn(Optional.of(trainer));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        userService.assignRole(user.getId(), Role.RoleName.TRAINER);
        userService.changeStatus(user.getId(), false, admin);

        assertThat(output.getOut())
                .contains("ROLE_ASSIGNED userId=" + user.getId() + " role=TRAINER")
                .contains("ACCOUNT_STATUS_CHANGED userId=" + user.getId() + " active=false by=" + admin);
    }
}
