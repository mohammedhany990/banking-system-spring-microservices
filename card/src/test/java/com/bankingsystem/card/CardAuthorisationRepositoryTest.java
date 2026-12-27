package com.bankingsystem.card;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import com.bankingsystem.card.entity.AuthorisationOutcome;
import com.bankingsystem.card.entity.CardAuthorisation;
import com.bankingsystem.card.repository.CardAuthorisationRepository;

@DataJpaTest
@AutoConfigureTestDatabase
@TestPropertySource(properties = "spring.flyway.enabled=false")
class CardAuthorisationRepositoryTest {

    @Autowired
    private CardAuthorisationRepository repository;

    private CardAuthorisation row(String amount, AuthorisationOutcome outcome, Instant when, String reference) {
        return repository.save(CardAuthorisation.builder()
                .cardId(7L)
                .merchant("Bookshop")
                .amount(new BigDecimal(amount))
                .currency("EGP")
                .exchangeRate(BigDecimal.ONE)
                .amountInEgp(new BigDecimal(amount))
                .outcome(outcome)
                .declineCode(outcome == AuthorisationOutcome.DECLINED ? "CARD_PERIOD_LIMIT_EXCEEDED" : null)
                .reference(reference)
                .occurredAt(when)
                .build());
    }

    @Test
    void thePeriodSpendCountsApprovedPaymentsOnly() {
        Instant now = Instant.now();
        row("100.00", AuthorisationOutcome.APPROVED, now, "CA-1");
        row("50.50", AuthorisationOutcome.APPROVED, now, "CA-2");
        row("999.00", AuthorisationOutcome.DECLINED, now, "CA-3");

        BigDecimal spend = repository.spendSince(7L, AuthorisationOutcome.APPROVED, now.minus(1, ChronoUnit.HOURS));

        assertEquals(0, new BigDecimal("150.50").compareTo(spend));
    }

    @Test
    void thePeriodSpendIgnoresPaymentsBeforeTheWindowAndOnAnotherCard() {
        Instant now = Instant.now();
        row("100.00", AuthorisationOutcome.APPROVED, now.minus(40, ChronoUnit.DAYS), "CA-OLD");
        row("70.00", AuthorisationOutcome.APPROVED, now, "CA-NEW");

        BigDecimal spend = repository.spendSince(7L, AuthorisationOutcome.APPROVED, now.minus(1, ChronoUnit.DAYS));

        assertEquals(0, new BigDecimal("70.00").compareTo(spend));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                repository.spendSince(8L, AuthorisationOutcome.APPROVED, now.minus(1, ChronoUnit.DAYS))));
    }

    @Test
    void theNewestPaymentComesFirst() {
        Instant now = Instant.now();
        row("10.00", AuthorisationOutcome.APPROVED, now.minus(2, ChronoUnit.HOURS), "CA-FIRST");
        row("20.00", AuthorisationOutcome.APPROVED, now, "CA-LAST");

        List<CardAuthorisation> recent = repository.findTop50ByCardIdOrderByOccurredAtDesc(7L);

        assertEquals("CA-LAST", recent.get(0).getReference());
        assertEquals("CA-FIRST", recent.get(1).getReference());
    }
}
