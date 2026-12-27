package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class TotpReplayGuardTest {

    private final InMemoryLoginAttemptStore store = new InMemoryLoginAttemptStore();
    private final TotpReplayGuard guard = new TotpReplayGuard(store);

    @Test
    void aCodeThatWasUsedCannotBeUsedAgain() {
        guard.remember(9L, 100L);

        assertTrue(guard.alreadyUsed(9L, 100L));
    }

    @Test
    void aCodeFromAnEarlierStepCannotBeUsedAfterANewerOne() {
        guard.remember(9L, 100L);

        assertTrue(guard.alreadyUsed(9L, 99L));
        assertFalse(guard.alreadyUsed(9L, 101L));
    }

    @Test
    void theMemoryLapsesWithTheCode() {
        guard.remember(9L, 100L);
        store.advance(Duration.ofMinutes(6));

        assertFalse(guard.alreadyUsed(9L, 100L));
    }

    @Test
    void oneAccountDoesNotUseUpAnotherAccountsCode() {
        guard.remember(9L, 100L);

        assertFalse(guard.alreadyUsed(10L, 100L));
    }
}
