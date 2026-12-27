package com.bankingsystem.user.service;

import java.time.Duration;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Remembers the time step of the last authenticator code a person used, so the same code is
 * refused if it comes back. The memory outlives the code's own validity window only a little,
 * because a code older than that cannot verify in the first place.
 */
@Service
@RequiredArgsConstructor
public class TotpReplayGuard {

    private static final Duration MEMORY = Duration.ofMinutes(5);
    private static final String USED_STEP = "auth:totp:used:";

    private final LoginAttemptStore store;

    public boolean alreadyUsed(Long userId, long step) {
        String stored = store.recall(USED_STEP + userId);
        return stored != null && Long.parseLong(stored) >= step;
    }

    public void remember(Long userId, long step) {
        store.remember(USED_STEP + userId, Long.toString(step), MEMORY);
    }
}
