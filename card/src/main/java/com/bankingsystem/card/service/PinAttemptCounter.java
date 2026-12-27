package com.bankingsystem.card.service;

import java.time.Duration;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.card.entity.Card;
import com.bankingsystem.card.entity.CardAction;
import com.bankingsystem.card.repository.CardRepository;

import lombok.RequiredArgsConstructor;

/**
 * Counts wrong PINs and locks the PIN for a while once there have been too many. The count has
 * to survive the request that refused it, so it commits in its own transaction.
 */
@Service
@RequiredArgsConstructor
public class PinAttemptCounter {

    static final int ATTEMPTS_BEFORE_LOCK = 3;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    private final CardRepository cardRepository;
    private final CardAuditLog cardAuditLog;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordWrongPin(Card card) {
        Card stored = cardRepository.findById(card.getId()).orElse(card);
        int attempts = stored.getPinAttempts() + 1;
        boolean locking = attempts >= ATTEMPTS_BEFORE_LOCK;
        stored.setPinAttempts(locking ? 0 : attempts);
        stored.setPinLockedUntil(locking ? LocalDateTime.now().plus(LOCK_DURATION) : null);
        cardRepository.save(stored);
        card.setPinAttempts(stored.getPinAttempts());
        card.setPinLockedUntil(stored.getPinLockedUntil());
        cardAuditLog.record(card.getId(), locking ? CardAction.PIN_LOCKED : CardAction.PIN_ATTEMPT_FAILED,
                locking
                        ? "PIN locked for " + LOCK_DURATION.toMinutes() + " minutes after "
                                + ATTEMPTS_BEFORE_LOCK + " wrong attempts"
                        : "Wrong current PIN, attempt " + attempts + " of " + ATTEMPTS_BEFORE_LOCK);
    }
}
