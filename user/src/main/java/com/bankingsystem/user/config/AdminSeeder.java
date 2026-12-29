package com.bankingsystem.user.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;

import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The one administrator account the demo ships with.
 *
 * It is seeded to the credentials the owner asked for, and it is repaired rather than duplicated:
 * if an administrator already exists, that row is moved to the configured login instead of a
 * second administrator appearing beside it. That matters because an existing database already has
 * the old administrator row, and a seeder that only ran on an empty table would leave it there and
 * the documented login would not work.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    @Value("${ADMIN_USERNAME:admin@admin.com}")
    private String adminUsername;

    @Value("${ADMIN_EMAIL:admin@admin.com}")
    private String adminEmail;

    @Value("${ADMIN_PASSWORD:12345678}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String configuredEmail = adminEmail == null || adminEmail.isBlank() ? "admin@admin.com" : adminEmail.trim();
        String configuredUsername = adminUsername == null || adminUsername.isBlank()
                ? configuredEmail
                : adminUsername.trim();
        String configuredPassword = adminPassword == null || adminPassword.isBlank() ? "12345678" : adminPassword;

        User existing = userRepository.findByRole(Role.ADMIN).stream()
                .min(Comparator.comparing(User::getId))
                .or(() -> userRepository.findByEmailIgnoreCase(configuredEmail))
                .or(() -> userRepository.findByUsername(configuredUsername))
                .orElse(null);

        if (existing == null) {
            userRepository.save(User.builder()
                    .fullName("System Administrator")
                    .username(configuredUsername)
                    .email(configuredEmail)
                    .password(passwordEncoder.encode(configuredPassword))
                    .role(Role.ADMIN)
                    .totpEnabled(false)
                    .build());
            log.info("Seeded the administrator account '{}'", configuredEmail);
            return;
        }

        String username = configuredUsername;
        String email = configuredEmail;
        if (takenByAnother(username, email, existing.getId())) {
            log.warn("Another account already uses '{}' or '{}'; the administrator keeps its current login '{}'",
                    username, email, existing.getUsername());
            username = existing.getUsername();
            email = existing.getEmail();
        }

        boolean unchanged = username.equals(existing.getUsername())
                && email.equals(existing.getEmail())
                && existing.getRole() == Role.ADMIN
                && passwordEncoder.matches(configuredPassword, existing.getPassword());
        if (unchanged) {
            return;
        }

        existing.setUsername(username);
        existing.setEmail(email);
        existing.setPassword(passwordEncoder.encode(configuredPassword));
        existing.setRole(Role.ADMIN);
        userRepository.save(existing);
        log.info("Administrator account repaired to the configured login '{}'", email);
    }

    private boolean takenByAnother(String username, String email, Long adminId) {
        return userRepository.findByUsername(username)
                .filter(other -> !other.getId().equals(adminId))
                .isPresent()
                || userRepository.findByEmailIgnoreCase(email)
                        .filter(other -> !other.getId().equals(adminId))
                        .isPresent();
    }
}
