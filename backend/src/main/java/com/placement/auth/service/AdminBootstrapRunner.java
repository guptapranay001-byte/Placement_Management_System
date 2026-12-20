package com.placement.auth.service;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.common.util.EmailNormalizer;
import com.placement.config.AdminBootstrapProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

/**
 * Controlled startup runner that provisions the initial SUPER_ADMIN user only when explicitly enabled
 * via environment configuration and only when no SUPER_ADMIN user exists yet.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Pattern BASIC_EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final AdminBootstrapProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.isEnabled()) {
            return;
        }

        String fullName = properties.getFullName() == null ? "" : properties.getFullName().trim();
        if (!StringUtils.hasText(fullName) || fullName.length() < 2 || fullName.length() > 120) {
            throw new IllegalStateException(
                    "ADMIN_BOOTSTRAP_FULL_NAME is required (2-120 characters) when admin bootstrap is enabled."
            );
        }

        String normalizedEmail = EmailNormalizer.normalize(properties.getEmail());
        if (!StringUtils.hasText(normalizedEmail)
                || normalizedEmail.length() > 255
                || !BASIC_EMAIL_PATTERN.matcher(normalizedEmail).matches()) {
            throw new IllegalStateException(
                    "A valid ADMIN_BOOTSTRAP_EMAIL is required when admin bootstrap is enabled."
            );
        }

        String rawPassword = properties.getPassword();
        if (!StringUtils.hasText(rawPassword) || rawPassword.length() < 8 || rawPassword.length() > 72) {
            throw new IllegalStateException(
                    "ADMIN_BOOTSTRAP_PASSWORD is required (8-72 characters) when admin bootstrap is enabled."
            );
        }

        if (userRepository.existsByRole(UserRole.SUPER_ADMIN)) {
            log.info("Admin bootstrap skipped: a SUPER_ADMIN account already exists.");
            return;
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalStateException(
                    "Admin bootstrap aborted: an account with the configured email already exists."
            );
        }

        User admin = new User();
        admin.setFullName(fullName);
        admin.setEmail(normalizedEmail);
        admin.setPassword(passwordEncoder.encode(rawPassword));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        admin.setEmailVerified(true);
        admin.setInstitution(null);
        admin.setBranch(null);
        admin.setEmailVerifiedAt(LocalDateTime.now(clock));

        userRepository.save(admin);
        log.info("Initial SUPER_ADMIN account created via controlled bootstrap for email={}", normalizedEmail);
    }
}
