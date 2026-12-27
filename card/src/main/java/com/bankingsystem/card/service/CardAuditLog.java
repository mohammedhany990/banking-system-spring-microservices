package com.bankingsystem.card.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.card.entity.CardAction;
import com.bankingsystem.card.entity.CardAuditEvent;
import com.bankingsystem.card.repository.CardAuditEventRepository;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

import lombok.RequiredArgsConstructor;

/**
 * Writes the card audit trail. Each entry commits in its own transaction, so a refused action
 * still leaves the record of who tried it and why it was refused.
 */
@Service
@RequiredArgsConstructor
public class CardAuditLog {

    private final CardAuditEventRepository cardAuditEventRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long cardId, CardAction action, String detail) {
        AuthenticatedCaller caller = CallerContext.current();
        cardAuditEventRepository.save(CardAuditEvent.builder()
                .cardId(cardId)
                .action(action)
                .actorUsername(caller == null || caller.username() == null ? "system" : caller.username())
                .actorUserId(caller == null ? null : caller.userId())
                .detail(detail)
                .occurredAt(Instant.now())
                .build());
    }
}
