package com.bankingsystem.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.bankingsystem.card.entity.Card;
import com.bankingsystem.card.entity.CardNetwork;
import com.bankingsystem.card.entity.CardStatus;
import com.bankingsystem.card.entity.CardType;
import com.bankingsystem.card.entity.LimitPeriod;
import com.bankingsystem.card.issuing.AuthorisationDecision;
import com.bankingsystem.card.issuing.AuthorisationPolicy;

class AuthorisationPolicyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

    private Card card() {
        return Card.builder()
                .id(1L)
                .cardNumber("0900000000000000")
                .cardHolderName("Journey Tester")
                .expiryDate(TODAY.plusYears(2))
                .cardNetwork(CardNetwork.VISA)
                .cardType(CardType.DEBIT)
                .status(CardStatus.ACTIVE)
                .accountId(1L)
                .perTransactionLimit(new BigDecimal("10000.00"))
                .periodLimit(new BigDecimal("40000.00"))
                .periodType(LimitPeriod.MONTHLY)
                .internationalEnabled(false)
                .build();
    }

    private AuthorisationDecision decide(Card card, String amountInEgp, boolean foreign, String spent) {
        return AuthorisationPolicy.decide(card, new BigDecimal(amountInEgp), foreign, new BigDecimal(spent), TODAY);
    }

    @Test
    void aForeignPaymentIsRefusedWhileInternationalUseIsOff() {
        AuthorisationDecision decision = decide(card(), "100.00", true, "0");

        assertFalse(decision.approved());
        assertEquals("CARD_INTERNATIONAL_USE_DISABLED", decision.declineCode());
    }

    @Test
    void theSameCardStillPaysInTheAccountCurrency() {
        AuthorisationDecision decision = decide(card(), "100.00", false, "0");

        assertTrue(decision.approved());
        assertNull(decision.declineCode());
    }

    @Test
    void turningInternationalUseOnLetsTheForeignPaymentThrough() {
        Card card = card();
        card.setInternationalEnabled(true);

        assertTrue(decide(card, "100.00", true, "0").approved());
    }

    @Test
    void aPaymentAboveThePerTransactionLimitIsRefused() {
        AuthorisationDecision decision = decide(card(), "10000.01", false, "0");

        assertFalse(decision.approved());
        assertEquals("CARD_TRANSACTION_LIMIT_EXCEEDED", decision.declineCode());
    }

    @Test
    void aPaymentExactlyOnThePerTransactionLimitIsAllowed() {
        assertTrue(decide(card(), "10000.00", false, "0").approved());
    }

    @Test
    void aPaymentThatWouldCrossThePeriodLimitIsRefused() {
        AuthorisationDecision decision = decide(card(), "5000.00", false, "35000.01");

        assertFalse(decision.approved());
        assertEquals("CARD_PERIOD_LIMIT_EXCEEDED", decision.declineCode());
    }

    @Test
    void aPaymentThatEndsExactlyOnThePeriodLimitIsAllowed() {
        assertTrue(decide(card(), "5000.00", false, "35000.00").approved());
    }

    @Test
    void aCardThatIsNotActiveCannotPay() {
        Card frozen = card();
        frozen.setStatus(CardStatus.FROZEN);

        AuthorisationDecision decision = decide(frozen, "10.00", false, "0");

        assertFalse(decision.approved());
        assertEquals("CARD_NOT_ACTIVE", decision.declineCode());
    }

    @Test
    void anExpiredCardCannotPay() {
        Card expired = card();
        expired.setExpiryDate(TODAY.minusDays(1));

        AuthorisationDecision decision = decide(expired, "10.00", false, "0");

        assertFalse(decision.approved());
        assertEquals("CARD_EXPIRED", decision.declineCode());
    }

    @Test
    void aCardWithNoLimitsOnlyHasToBeActive() {
        Card unlimited = card();
        unlimited.setPerTransactionLimit(null);
        unlimited.setPeriodLimit(null);

        assertTrue(decide(unlimited, "999999.00", false, "0").approved());
    }
}
