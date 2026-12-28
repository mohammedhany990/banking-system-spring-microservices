package com.bankingsystem.user.service;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Rewrites the authenticator setup keys an earlier version stored in plaintext.
 *
 * Runs once at start-up, before the service answers a request, and only touches rows without the
 * version prefix the cipher writes, so a restart changes nothing. Only the number of rows is
 * logged; a setup key never reaches the log.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TotpSecretEncryption implements ApplicationRunner {

    private final UserRepository userRepository;
    private final TotpSecretCipher cipher;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<User> legacy = userRepository.findWithTotpSecret().stream()
                .filter(user -> !cipher.isEncrypted(user.getTotpSecret()))
                .toList();
        if (legacy.isEmpty()) {
            return;
        }
        legacy.forEach(user -> user.setTotpSecret(cipher.encrypt(user.getTotpSecret())));
        userRepository.saveAll(legacy);
        log.info("Encrypted {} authenticator setup keys that were stored in plaintext", legacy.size());
    }
}
