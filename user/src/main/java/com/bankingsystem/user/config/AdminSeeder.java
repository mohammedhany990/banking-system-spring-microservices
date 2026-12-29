package com.bankingsystem.user.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdminSeeder implements ApplicationRunner {

    private static final String PUBLISHED_PASSWORD = "12345678";
    private static final int MINIMUM_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    @Value("${ADMIN_USERNAME:admin@admin.com}")
    private String adminUsername;

    @Value("${ADMIN_EMAIL:admin@admin.com}")
    private String adminEmail;

    @Value("${ADMIN_PASSWORD:}")
    private String adminPassword;

    @Value("${ADMIN_PASSWORD_FILE:}")
    private String adminPasswordFile;

    @Value("${ADMIN_PASSWORD_RESET:false}")
    private boolean resetPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String configuredEmail = StringUtils.hasText(adminEmail) ? adminEmail.trim() : "admin@admin.com";
        String configuredUsername = StringUtils.hasText(adminUsername) ? adminUsername.trim() : configuredEmail;

        Optional<User> existing = userRepository.findByRole(Role.ADMIN).stream()
                .min(Comparator.comparing(User::getId));
        if (existing.isPresent()) {
            keepOperator(existing.get(), configuredUsername, configuredEmail);
            return;
        }

        userRepository.save(User.builder()
                .fullName("System Administrator")
                .username(configuredUsername)
                .email(configuredEmail)
                .password(passwordEncoder.encode(passwordToSeed()))
                .role(Role.ADMIN)
                .totpEnabled(false)
                .build());
        log.info("Created the operator account '{}'", configuredEmail);
    }

    private void keepOperator(User operator, String username, String email) {
        boolean loginChanged = !username.equals(operator.getUsername()) || !email.equals(operator.getEmail());
        if (loginChanged && !takenByAnother(username, email, operator.getId())) {
            operator.setUsername(username);
            operator.setEmail(email);
            userRepository.save(operator);
            log.info("Moved the operator account to the configured login '{}'", email);
        }
        if (!resetPassword) {
            return;
        }
        if (!StringUtils.hasText(adminPassword)) {
            log.warn("ADMIN_PASSWORD_RESET is on but no ADMIN_PASSWORD is configured, so the operator's password was left as it is");
            return;
        }
        operator.setPassword(passwordEncoder.encode(passwordToSeed()));
        userRepository.save(operator);
        log.warn("ADMIN_PASSWORD_RESET is on: the operator's password was set from ADMIN_PASSWORD. Turn it off again");
    }

    private String passwordToSeed() {
        if (StringUtils.hasText(adminPassword)) {
            String supplied = adminPassword.trim();
            if (PUBLISHED_PASSWORD.equals(supplied)) {
                throw new IllegalStateException(
                        "ADMIN_PASSWORD is the password this repository publishes. Set one of your own");
            }
            if (supplied.length() < MINIMUM_PASSWORD_LENGTH) {
                throw new IllegalStateException("ADMIN_PASSWORD is shorter than " + MINIMUM_PASSWORD_LENGTH
                        + " characters, which is not enough for an account that can read every customer");
            }
            return supplied;
        }
        String generated = generatedPassword();
        if (generated != null) {
            return generated;
        }
        throw new IllegalStateException("No operator password is configured. Set ADMIN_PASSWORD, or start the"
                + " stack with docker compose, which generates one and keeps it in the banking-secrets volume");
    }

    private String generatedPassword() {
        if (!StringUtils.hasText(adminPasswordFile)) {
            return null;
        }
        Path path = Path.of(adminPasswordFile.trim());
        if (!Files.isReadable(path)) {
            return null;
        }
        try {
            String fromFile = Files.readString(path).trim();
            if (fromFile.isEmpty() || PUBLISHED_PASSWORD.equals(fromFile)) {
                return null;
            }
            return fromFile;
        } catch (IOException e) {
            log.warn("Could not read the generated operator password at {}: {}", path, e.getMessage());
            return null;
        }
    }

    private boolean takenByAnother(String username, String email, Long operatorId) {
        return userRepository.findByUsername(username)
                .filter(other -> !other.getId().equals(operatorId))
                .isPresent()
                || userRepository.findByEmailIgnoreCase(email)
                        .filter(other -> !other.getId().equals(operatorId))
                        .isPresent();
    }
}
