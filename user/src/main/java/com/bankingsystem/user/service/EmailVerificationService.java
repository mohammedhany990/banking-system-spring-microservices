package com.bankingsystem.user.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.bankingsystem.contract.ServiceSecret;
import com.bankingsystem.user.client.EmailVerificationNotificationClient;
import com.bankingsystem.user.dto.EmailVerificationEmailRequest;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.EmailAlreadyVerifiedException;
import com.bankingsystem.user.exception.EmailVerificationAttemptsExceededException;
import com.bankingsystem.user.exception.EmailVerificationCodeExpiredException;
import com.bankingsystem.user.exception.EmailVerificationCodeInvalidException;
import com.bankingsystem.user.exception.EmailVerificationNotSentException;
import com.bankingsystem.user.exception.EmailVerificationResendTooSoonException;
import com.bankingsystem.user.exception.EmailVerificationThrottledException;
import com.bankingsystem.user.repository.UserRepository;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class EmailVerificationService {

    static final String CODE_KEY = "auth:email-verification:code:";
    static final String CODE_ATTEMPTS_KEY = "auth:email-verification:code-attempts:";
    static final String RESEND_KEY = "auth:email-verification:resend:";
    static final String USER_ATTEMPTS_KEY = "auth:email-verification:user-attempts:";
    static final String NETWORK_ATTEMPTS_KEY = "auth:email-verification:network-attempts:";
    static final String NETWORK_SENDS_KEY = "auth:email-verification:network-sends:";

    public record Issued(boolean codeSent, Duration lifetime, Duration resendAfter) {
    }

    private final LoginAttemptStore store;
    private final UserRepository userRepository;
    private final EmailVerificationNotificationClient notificationClient;
    private final Clock clock;
    private final SecretKeySpec hashKey;
    private final String notificationToken;
    private final Duration lifetime;
    private final Duration resendCooldown;
    private final int attemptsPerCode;
    private final int userAttempts;
    private final Duration userWindow;
    private final int networkAttempts;
    private final Duration networkWindow;
    private final int networkSends;
    private final Duration networkSendWindow;
    private final SecureRandom random = new SecureRandom();

    public EmailVerificationService(
            LoginAttemptStore store,
            UserRepository userRepository,
            EmailVerificationNotificationClient notificationClient,
            Clock clock,
            @Value("${jwt.secret:}") String jwtSecret,
            @Value("${INTERNAL_NOTIFICATION_TOKEN:${PASSWORD_RESET_NOTIFICATION_TOKEN:}}") String notificationToken,
            @Value("${banking.email-verification.code-lifetime:PT10M}") Duration lifetime,
            @Value("${banking.email-verification.resend-cooldown:PT60S}") Duration resendCooldown,
            @Value("${banking.email-verification.attempts-per-code:5}") int attemptsPerCode,
            @Value("${banking.email-verification.attempts:10}") int userAttempts,
            @Value("${banking.email-verification.attempts-window:PT15M}") Duration userWindow,
            @Value("${banking.email-verification.network-attempts:30}") int networkAttempts,
            @Value("${banking.email-verification.network-window:PT15M}") Duration networkWindow,
            @Value("${banking.email-verification.network-sends:20}") int networkSends,
            @Value("${banking.email-verification.network-send-window:PT1H}") Duration networkSendWindow) {
        this.store = store;
        this.userRepository = userRepository;
        this.notificationClient = notificationClient;
        this.clock = clock;
        this.hashKey = deriveHashKey(jwtSecret);
        this.notificationToken = ServiceSecret.require("INTERNAL_NOTIFICATION_TOKEN", notificationToken, 32);
        this.lifetime = lifetime;
        this.resendCooldown = resendCooldown;
        this.attemptsPerCode = attemptsPerCode;
        this.userAttempts = userAttempts;
        this.userWindow = userWindow;
        this.networkAttempts = networkAttempts;
        this.networkWindow = networkWindow;
        this.networkSends = networkSends;
        this.networkSendWindow = networkSendWindow;
    }

    public Issued issue(User user, String language, String clientIp) {
        refuseWhenNetworkSendsExhausted(clientIp);
        Instant now = clock.instant();
        if (!store.rememberIfAbsent(RESEND_KEY + user.getId(),
                String.valueOf(now.plus(resendCooldown).toEpochMilli()), resendCooldown)) {
            throw new EmailVerificationResendTooSoonException(SignInThrottle.describe(cooldownRemaining(user.getId())));
        }

        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        store.remember(CODE_KEY + user.getId(), hash(user.getId(), code) + ":" + now.plus(lifetime).toEpochMilli(),
                lifetime);
        store.clear(CODE_ATTEMPTS_KEY + user.getId());
        if (clientIp != null) {
            store.increment(NETWORK_SENDS_KEY + clientIp, networkSendWindow);
        }

        try {
            notificationClient.sendVerificationCode(notificationToken, new EmailVerificationEmailRequest(
                    user.getEmail(), code, user.getCustomerId(), language(language)));
        } catch (RuntimeException failure) {
            log.warn("The confirmation code email could not be queued for user {}", user.getId());
            forget(user.getId());
            throw new EmailVerificationNotSentException();
        }
        return new Issued(true, lifetime, resendCooldown);
    }

    public Issued resend(String email, String language, String clientIp) {
        User user = userRepository.findByEmailIgnoreCase(email == null ? "" : email.trim()).orElse(null);
        if (user == null || user.isEmailVerified()) {
            return new Issued(false, lifetime, Duration.ZERO);
        }
        return issue(user, language, clientIp);
    }

    public User consume(String email, String code, String clientIp) {
        refuseWhenNetworkAttemptsExhausted(clientIp);
        User user = userRepository.findByEmailIgnoreCase(email == null ? "" : email.trim()).orElse(null);
        if (user == null) {
            countAttempt(null, clientIp);
            throw new EmailVerificationCodeInvalidException();
        }
        if (user.isEmailVerified()) {
            throw new EmailAlreadyVerifiedException();
        }
        if (store.count(USER_ATTEMPTS_KEY + user.getId()) >= userAttempts) {
            throw new EmailVerificationThrottledException(SignInThrottle.describe(userWindow));
        }

        String stored = store.recall(CODE_KEY + user.getId());
        if (stored == null) {
            countAttempt(user.getId(), clientIp);
            throw new EmailVerificationCodeExpiredException();
        }
        int split = stored.lastIndexOf(':');
        String expected = stored.substring(0, split);
        long expiresAt = Long.parseLong(stored.substring(split + 1));
        if (clock.instant().toEpochMilli() >= expiresAt) {
            forget(user.getId());
            countAttempt(user.getId(), clientIp);
            throw new EmailVerificationCodeExpiredException();
        }
        if (store.count(CODE_ATTEMPTS_KEY + user.getId()) >= attemptsPerCode) {
            forget(user.getId());
            throw new EmailVerificationAttemptsExceededException();
        }

        String submitted = hash(user.getId(), code == null ? "" : code.trim());
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                submitted.getBytes(StandardCharsets.UTF_8))) {
            long wrong = store.increment(CODE_ATTEMPTS_KEY + user.getId(), lifetime);
            countAttempt(user.getId(), clientIp);
            if (wrong >= attemptsPerCode) {
                forget(user.getId());
                throw new EmailVerificationAttemptsExceededException();
            }
            throw new EmailVerificationCodeInvalidException();
        }

        forget(user.getId());
        store.clear(USER_ATTEMPTS_KEY + user.getId());
        return user;
    }

    public Duration cooldownRemaining(Long userId) {
        String stored = store.recall(RESEND_KEY + userId);
        if (stored == null) {
            return Duration.ZERO;
        }
        long left = Long.parseLong(stored) - clock.instant().toEpochMilli();
        return left <= 0 ? Duration.ZERO : Duration.ofMillis(left);
    }

    private void refuseWhenNetworkSendsExhausted(String clientIp) {
        if (clientIp != null && store.count(NETWORK_SENDS_KEY + clientIp) >= networkSends) {
            throw new EmailVerificationThrottledException(SignInThrottle.describe(networkSendWindow));
        }
    }

    private void refuseWhenNetworkAttemptsExhausted(String clientIp) {
        if (clientIp != null && store.count(NETWORK_ATTEMPTS_KEY + clientIp) >= networkAttempts) {
            throw new EmailVerificationThrottledException(SignInThrottle.describe(networkWindow));
        }
    }

    private void countAttempt(Long userId, String clientIp) {
        if (userId != null) {
            store.increment(USER_ATTEMPTS_KEY + userId, userWindow);
        }
        if (clientIp != null) {
            store.increment(NETWORK_ATTEMPTS_KEY + clientIp, networkWindow);
        }
    }

    private void forget(Long userId) {
        store.clear(CODE_KEY + userId);
        store.clear(CODE_ATTEMPTS_KEY + userId);
        store.clear(RESEND_KEY + userId);
    }

    private String language(String value) {
        return value != null && value.trim().toLowerCase(Locale.ROOT).startsWith("ar") ? "ar" : "en";
    }

    private String hash(Long userId, String code) {
        if (hashKey == null) {
            throw new IllegalStateException("A JWT secret is required to protect confirmation codes.");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hashKey);
            return HexFormat.of().formatHex(mac.doFinal((userId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Confirmation code hashing is unavailable.", ex);
        }
    }

    private static SecretKeySpec deriveHashKey(String jwtSecret) {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return new SecretKeySpec(
                    mac.doFinal("hany-bank/email-verification-otp/v1".getBytes(StandardCharsets.UTF_8)),
                    "HmacSHA256");
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Confirmation code hashing is unavailable.", ex);
        }
    }
}
