package com.project3.lms.identity.config;

import com.project3.lms.identity.service.AuthService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FirstAdminTest {

    private final AuthService auth = mock(AuthService.class);

    @Test
    void doesNothingWithoutAnEmailOrPassword() {
        new FirstAdmin(auth, "", "secret").run(null);
        new FirstAdmin(auth, "admin@lms.test", " ").run(null);

        verifyNoInteractions(auth);
    }

    @Test
    void createsTheAdminWhenThereIsNone() {
        when(auth.createFirstAdmin("admin@lms.test", "secret")).thenReturn(true);

        new FirstAdmin(auth, "admin@lms.test", "secret").run(null);

        verify(auth).createFirstAdmin("admin@lms.test", "secret");
    }

    @Test
    void anAdminAlreadyThereIsFine() {
        when(auth.createFirstAdmin("admin@lms.test", "secret")).thenReturn(false);

        new FirstAdmin(auth, "admin@lms.test", "secret").run(null);

        verify(auth).createFirstAdmin("admin@lms.test", "secret");
    }

    @Test
    void aFailureDoesNotStopStartup() {
        when(auth.createFirstAdmin("admin@lms.test", "secret")).thenThrow(new IllegalStateException("db down"));

        new FirstAdmin(auth, "admin@lms.test", "secret").run(null);
    }
}
