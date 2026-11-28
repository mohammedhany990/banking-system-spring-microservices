package com.bankingsystem.loan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.bankingsystem.loan.helper.LoanCalculator;

class LoanCalculatorTest {

    @Test
    void zeroInterestSplitsEvenly() {
        LoanCalculator.LoanQuote quote = LoanCalculator.quote(new BigDecimal("12000"), 12, 0.0);
        assertEquals(0, new BigDecimal("1000.00").compareTo(quote.monthlyPayment()));
        assertEquals(0, new BigDecimal("12000.00").compareTo(quote.totalPayment()));
        assertEquals(0, BigDecimal.ZERO.compareTo(quote.totalInterest()));
        assertEquals(12, quote.schedule().size());
        assertEquals(0, BigDecimal.ZERO.compareTo(quote.schedule().get(11).remainingBalance()));
    }

    @Test
    void annuityMatchesKnownValue() {
        LoanCalculator.LoanQuote quote = LoanCalculator.quote(new BigDecimal("10000"), 12, 12.0);
        assertEquals(0, new BigDecimal("888.49").compareTo(quote.monthlyPayment()));
        assertTrue(quote.totalInterest().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(0, BigDecimal.ZERO.compareTo(quote.schedule().get(11).remainingBalance()));
    }

    @Test
    void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class,
                () -> LoanCalculator.quote(new BigDecimal("-1"), 12, 5.0));
        assertThrows(IllegalArgumentException.class,
                () -> LoanCalculator.quote(new BigDecimal("100"), 0, 5.0));
        assertThrows(IllegalArgumentException.class,
                () -> LoanCalculator.quote(new BigDecimal("100"), 12, -1.0));
    }
}
