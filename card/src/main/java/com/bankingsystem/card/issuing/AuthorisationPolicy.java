package com.bankingsystem.card.issuing;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.bankingsystem.card.entity.Card;
import com.bankingsystem.card.entity.CardStatus;

/**
 * The rules a card payment has to pass, in the order a real issuer applies them. Every rule is
 * decided here, on the server, from the card as it is stored: the screen hiding a control is
 * never what stops a payment.
 */
public final class AuthorisationPolicy {

    private AuthorisationPolicy() {
    }

    public static AuthorisationDecision decide(Card card, BigDecimal amountInEgp, boolean foreignCurrency,
            BigDecimal spendThisPeriod, LocalDate today) {
        if (card.getStatus() != CardStatus.ACTIVE) {
            return AuthorisationDecision.decline("CARD_NOT_ACTIVE");
        }
        if (card.getExpiryDate() != null && card.getExpiryDate().isBefore(today)) {
            return AuthorisationDecision.decline("CARD_EXPIRED");
        }
        if (foreignCurrency && !card.isInternationalEnabled()) {
            return AuthorisationDecision.decline("CARD_INTERNATIONAL_USE_DISABLED");
        }
        if (card.getPerTransactionLimit() != null && amountInEgp.compareTo(card.getPerTransactionLimit()) > 0) {
            return AuthorisationDecision.decline("CARD_TRANSACTION_LIMIT_EXCEEDED");
        }
        BigDecimal spent = spendThisPeriod == null ? BigDecimal.ZERO : spendThisPeriod;
        if (card.getPeriodLimit() != null && spent.add(amountInEgp).compareTo(card.getPeriodLimit()) > 0) {
            return AuthorisationDecision.decline("CARD_PERIOD_LIMIT_EXCEEDED");
        }
        return AuthorisationDecision.approve();
    }
}
