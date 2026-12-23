package com.project3.lms.identity.config;

import com.project3.lms.identity.service.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Only admins can create trainers and admins, so someone has to be first. Set ADMIN_EMAIL and
 * ADMIN_PASSWORD to create that account at startup. Ignored once any admin exists.
 */
@Component
public class FirstAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAdmin.class);

    private final AuthService authService;
    private final String email;
    private final String password;

    public FirstAdmin(AuthService authService,
                      @Value("${app.first-admin.email:}") String email,
                      @Value("${app.first-admin.password:}") String password) {
        this.authService = authService;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        try {
            if (authService.createFirstAdmin(email, password)) {
                log.info("Created the first admin account, {}", email);
            }
        } catch (RuntimeException ex) {
            log.error("Could not create the first admin account; trying again at the next start", ex);
        }
    }
}
