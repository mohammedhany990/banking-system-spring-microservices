package com.bankingsystem.card.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.card.entity.AuthorisationOutcome;
import com.bankingsystem.card.entity.CardAuthorisation;
import com.bankingsystem.card.entity.LimitPeriod;
import com.bankingsystem.card.issuing.CardSettings;
import com.bankingsystem.card.repository.CardAuthorisationRepository;

import lombok.RequiredArgsConstructor;

/**
 * The record of every payment a card was asked for, and the place the period limit is counted
 * from. A decline commits on its own so the customer can see it even though the payment failed.
 */
@Service
@RequiredArgsConstructor
public class CardAuthorisationLedger {

    private final CardAuthorisationRepository cardAuthorisationRepository;
    private final CardSettings cardSettings;

    /**
     * Writes the payment down before the account is asked for the money. It commits on its own,
     * so if the rest of the authorisation fails the row is still there and says what happened.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public CardAuthorisation recordPending(CardAuthorisation authorisation) {
        authorisation.setOutcome(AuthorisationOutcome.PENDING);
        return cardAuthorisationRepository.save(authorisation);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public CardAuthorisation recordApproved(CardAuthorisation authorisation) {
        authorisation.setOutcome(AuthorisationOutcome.APPROVED);
        return cardAuthorisationRepository.save(authorisation);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public CardAuthorisation recordDeclined(CardAuthorisation authorisation) {
        authorisation.setOutcome(AuthorisationOutcome.DECLINED);
        return cardAuthorisationRepository.save(authorisation);
    }

    /** The most recent payments this card was asked for, newest first. */
    public List<CardAuthorisation> recent(Long cardId) {
        return cardAuthorisationRepository.findTop50ByCardIdOrderByOccurredAtDesc(cardId);
    }

    /** What this card has already been approved for inside the current period. */
    public BigDecimal spendThisPeriod(Long cardId, LimitPeriod period) {
        LimitPeriod effective = period == null ? LimitPeriod.MONTHLY : period;
        return cardAuthorisationRepository.spendSince(cardId, AuthorisationOutcome.APPROVED,
                startOfPeriod(effective));
    }

    private Instant startOfPeriod(LimitPeriod period) {
        ZoneId zone = cardSettings.zone();
        LocalDate today = LocalDate.now(zone);
        LocalDate firstDay = switch (period) {
            case DAILY -> today;
            case WEEKLY -> today.with(DayOfWeek.MONDAY);
            case MONTHLY -> today.withDayOfMonth(1);
        };
        return firstDay.atStartOfDay(zone).toInstant();
    }
}
