package com.fulfilliq.config;

import com.fulfilliq.entity.AccountStatus;
import com.fulfilliq.entity.Role;
import com.fulfilliq.entity.User;
import com.fulfilliq.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bootstraps the initial SUPER_ADMIN account strictly from environment variables
 * (BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD) when no administrator exists yet.
 * Never logs or hardcodes credentials.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String bootstrapEmail;
    private final String bootstrapPassword;
    private final String bootstrapName;

    public AdminBootstrapRunner(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${BOOTSTRAP_ADMIN_EMAIL:}") String bootstrapEmail,
            @Value("${BOOTSTRAP_ADMIN_PASSWORD:}") String bootstrapPassword,
            @Value("${BOOTSTRAP_ADMIN_NAME:System Administrator}") String bootstrapName) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapEmail = bootstrapEmail != null ? bootstrapEmail.trim().toLowerCase() : "";
        this.bootstrapPassword = bootstrapPassword != null ? bootstrapPassword : "";
        this.bootstrapName = bootstrapName != null && !bootstrapName.isBlank()
                ? bootstrapName.trim()
                : "System Administrator";
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (bootstrapEmail.isEmpty() && bootstrapPassword.isEmpty()) {
            return;
        }
        if (bootstrapEmail.isEmpty() || bootstrapPassword.isEmpty()) {
            throw new IllegalStateException(
                    "Both BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD must be provided together.");
        }
        if (!userRepository.findByRoleOrderByFullNameAsc(Role.SUPER_ADMIN).isEmpty()) {
            log.info("Administrator account already exists; skipping bootstrap admin creation.");
            return;
        }
        if (bootstrapPassword.length() < 8) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must be at least 8 characters.");
        }
        if (userRepository.existsByEmailIgnoreCase(bootstrapEmail)) {
            throw new IllegalStateException(
                    "BOOTSTRAP_ADMIN_EMAIL conflicts with an existing non-administrator account.");
        }

        User admin = new User(
                bootstrapEmail,
                passwordEncoder.encode(bootstrapPassword),
                bootstrapName,
                null,
                Role.SUPER_ADMIN,
                AccountStatus.ACTIVE
        );
        userRepository.save(admin);
        log.info("Initial SUPER_ADMIN account bootstrapped for {}.", bootstrapEmail);
    }
}
