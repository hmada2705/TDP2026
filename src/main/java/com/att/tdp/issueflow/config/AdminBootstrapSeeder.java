package com.att.tdp.issueflow.config;

import com.att.tdp.issueflow.audit.Actor;
import com.att.tdp.issueflow.audit.AuditAction;
import com.att.tdp.issueflow.audit.AuditEntityType;
import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.user.Role;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The PDF requires every endpoint (including POST /users) to sit behind JWT auth, which
 * creates a chicken-and-egg problem on a fresh database: nobody can log in to create the
 * first user, and nobody can create a user without already being logged in.
 *
 * On an empty {@code users} table, this seeds a single bootstrap ADMIN account so the
 * very first login is always possible. Credentials are intentionally fixed/well-known
 * (and logged at startup) since this is a take-home assignment, not a production
 * deployment - documented in run.md.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapSeeder implements ApplicationRunner {

    public static final String USERNAME = "admin";
    public static final String PASSWORD = "admin123";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
        }

        User admin = userRepository.save(User.builder()
                .username(USERNAME)
                .email("admin@issueflow.local")
                .fullName("Bootstrap Admin")
                .role(Role.ADMIN)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .build());

        auditLogService.record(AuditAction.CREATE, AuditEntityType.USER, admin.getId(),
                Actor.SYSTEM, null, "Bootstrap admin account seeded on empty database");

        log.info("Seeded bootstrap admin account - username='{}' password='{}' (change/remove for real deployments)",
                USERNAME, PASSWORD);
    }
}
