package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.bankingsystem.user.exception.AccountLockedException;
import com.bankingsystem.user.exception.NetworkThrottledException;
import com.bankingsystem.user.exception.TotpLockedException;

class SignInThrottleTest {

    private static final String IP = "203.0.113.9";
    private static final Duration FIFTEEN_MINUTES = Duration.ofMinutes(15);

    private final InMemoryLoginAttemptStore store = new InMemoryLoginAttemptStore();
    private final SignInThrottle throttle = new SignInThrottle(store, 5, FIFTEEN_MINUTES, 30, 5, FIFTEEN_MINUTES);

    @Test
    void aBurstOfWrongPasswordsIsRefusedUntilTheWindowHasPassed() {
        for (int attempt = 0; attempt < 5; attempt++) {
            assertDoesNotThrow(() -> throttle.checkPasswordAllowed("journey", IP));
            throttle.recordPasswordFailure("journey", IP);
        }

        assertThrows(AccountLockedException.class, () -> throttle.checkPasswordAllowed("journey", IP));

        store.advance(Duration.ofMinutes(14));
        assertThrows(AccountLockedException.class, () -> throttle.checkPasswordAllowed("journey", IP));

        store.advance(Duration.ofMinutes(1));
        assertDoesNotThrow(() -> throttle.checkPasswordAllowed("journey", IP));
    }

    @Test
    void theRightPasswordClearsWhatIsLeftOfTheCount() {
        for (int attempt = 0; attempt < 4; attempt++) {
            throttle.recordPasswordFailure("journey", IP);
        }

        throttle.clearPasswordFailures("journey");
        throttle.recordPasswordFailure("journey", IP);

        assertDoesNotThrow(() -> throttle.checkPasswordAllowed("journey", IP));
    }

    @Test
    void aLockOnOneAccountLeavesAnotherAccountAlone() {
        for (int attempt = 0; attempt < 5; attempt++) {
            throttle.recordPasswordFailure("journey", IP);
        }

        assertThrows(AccountLockedException.class, () -> throttle.checkPasswordAllowed("journey", IP));
        assertDoesNotThrow(() -> throttle.checkPasswordAllowed("tester", IP));
    }

    @Test
    void oneSpellingOfAnIdentifierCoversEverySpellingOfIt() {
        for (int attempt = 0; attempt < 5; attempt++) {
            throttle.recordPasswordFailure("Journey@Example.com", IP);
        }

        assertThrows(AccountLockedException.class, () -> throttle.checkPasswordAllowed(" journey@example.com ", IP));
    }

    @Test
    void aBurstAcrossManyAccountsLocksTheNetwork() {
        for (int attempt = 0; attempt < 30; attempt++) {
            throttle.checkPasswordAllowed("account" + attempt, IP);
            throttle.recordPasswordFailure("account" + attempt, IP);
        }

        assertThrows(NetworkThrottledException.class, () -> throttle.checkPasswordAllowed("fresh", IP));
        assertDoesNotThrow(() -> throttle.checkPasswordAllowed("fresh", "198.51.100.4"));
    }

    @Test
    void aCallerWithNoAddressIsStillCountedAgainstItsAccount() {
        for (int attempt = 0; attempt < 5; attempt++) {
            throttle.recordPasswordFailure("journey", null);
        }

        assertThrows(AccountLockedException.class, () -> throttle.checkPasswordAllowed("journey", null));
    }

    @Test
    void wrongAuthenticatorCodesLockTwoStepSignInTemporarily() {
        for (int attempt = 0; attempt < 5; attempt++) {
            throttle.checkTotpAllowed(9L);
            throttle.recordTotpFailure(9L);
        }

        assertThrows(TotpLockedException.class, () -> throttle.checkTotpAllowed(9L));
        assertDoesNotThrow(() -> throttle.checkTotpAllowed(10L));

        store.advance(FIFTEEN_MINUTES);
        assertDoesNotThrow(() -> throttle.checkTotpAllowed(9L));
    }

    @Test
    void aCodeThatWorkedClearsTheTwoStepCount() {
        for (int attempt = 0; attempt < 4; attempt++) {
            throttle.recordTotpFailure(9L);
        }

        throttle.clearTotpFailures(9L);
        throttle.recordTotpFailure(9L);

        assertDoesNotThrow(() -> throttle.checkTotpAllowed(9L));
    }
}
