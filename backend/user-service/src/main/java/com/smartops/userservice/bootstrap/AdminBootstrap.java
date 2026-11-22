package com.smartops.userservice.bootstrap;

import com.smartops.userservice.domain.Role;
import com.smartops.userservice.domain.User;
import com.smartops.userservice.repository.UserRepository;
import com.smartops.userservice.service.UserEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Crée le premier administrateur au démarrage s'il n'en existe aucun (ADMIN_EMAIL / ADMIN_PASSWORD). */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private static final int MIN_PASSWORD_LENGTH = 10;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final UserEvents events;
    private final String adminEmail;
    private final String adminPassword;

    public AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder, UserEvents events,
                          @Value("${smartops.bootstrap.admin-email:}") String adminEmail,
                          @Value("${smartops.bootstrap.admin-password:}") String adminPassword) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        if (adminEmail.isBlank() || adminPassword.length() < MIN_PASSWORD_LENGTH) {
            log.warn("Aucun administrateur en base : définir ADMIN_EMAIL et ADMIN_PASSWORD ({} caractères minimum)",
                    MIN_PASSWORD_LENGTH);
            return;
        }
        User admin = users.save(new User(adminEmail, passwordEncoder.encode(adminPassword), "Admin", "SmartOps", Role.ADMIN, null));
        events.created(admin);
        log.info("Administrateur initial créé : {}", adminEmail);
    }
}
