package com.bankingsystem.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.bankingsystem.user.exception.AccountLockedException;
import com.bankingsystem.user.exception.NetworkThrottledException;
import com.bankingsystem.user.exception.TotpLockedException;

import lombok.extern.slf4j.Slf4j;

/**
 * Counts failed sign-ins and refuses more once there have been too many. Every counter lives
 * in Redis with the window as its expiry, so a lock is always temporary: nothing has to run to
 * release it, and the person gets back in as soon as the window has passed.
 *
 * The account counter is keyed by a digest of the identifier, not by the identifier itself, so
 * a store dump does not carry a list of email addresses, and an identifier that matches no
 * account is throttled exactly like one that does.
 */
@Service
@Slf4j
public class SignInThrottle {

    static final String ACCOUNT_FAILURES = "auth:password:account:";
    static final String NETWORK_FAILURES = "auth:password:network:";
    static final String TOTP_FAILURES = "auth:totp:account:";

    private final LoginAttemptStore store;
    private final int passwordAttempts;
    private final Duration passwordWindow;
    private final int networkAttempts;
    private final int totpAttempts;
    private final Duration totpWindow;

    public SignInThrottle(LoginAttemptStore store,
            @Value("${banking.login.password-attempts:5}") int passwordAttempts,
            @Value("${banking.login.password-window:PT15M}") Duration passwordWindow,
            @Value("${banking.login.network-attempts:30}") int networkAttempts,
            @Value("${banking.login.totp-attempts:5}") int totpAttempts,
            @Value("${banking.login.totp-window:PT15M}") Duration totpWindow) {
        this.store = store;
        this.passwordAttempts = passwordAttempts;
        this.passwordWindow = passwordWindow;
        this.networkAttempts = networkAttempts;
        this.totpAttempts = totpAttempts;
        this.totpWindow = totpWindow;
    }

    public void checkPasswordAllowed(String identifier, String clientIp) {
        if (store.count(accountKey(identifier)) >= passwordAttempts) {
            throw new AccountLockedException(describe(passwordWindow));
        }
        if (clientIp != null && store.count(networkKey(clientIp)) >= networkAttempts) {
            throw new NetworkThrottledException(describe(passwordWindow));
        }
    }

    public void recordPasswordFailure(String identifier, String clientIp) {
        store.increment(accountKey(identifier), passwordWindow);
        if (clientIp != null) {
            store.increment(networkKey(clientIp), passwordWindow);
        }
    }

    public void clearPasswordFailures(String identifier) {
        store.clear(accountKey(identifier));
    }

    public void checkTotpAllowed(Long userId) {
        if (store.count(totpKey(userId)) >= totpAttempts) {
            throw new TotpLockedException(describe(totpWindow));
        }
    }

    public void recordTotpFailure(Long userId) {
        store.increment(totpKey(userId), totpWindow);
    }

    public void clearTotpFailures(Long userId) {
        store.clear(totpKey(userId));
    }

    static String describe(Duration window) {
        if (window.toMinutes() >= 1) {
            return window.toMinutes() + (window.toMinutes() == 1 ? " minute" : " minutes");
        }
        return window.toSeconds() + (window.toSeconds() == 1 ? " second" : " seconds");
    }

    private String accountKey(String identifier) {
        return ACCOUNT_FAILURES + digest(identifier);
    }

    private String networkKey(String clientIp) {
        return NETWORK_FAILURES + clientIp;
    }

    private String totpKey(Long userId) {
        return TOTP_FAILURES + userId;
    }

    static String digest(String identifier) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(identifier.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 32);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
