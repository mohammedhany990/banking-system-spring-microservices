package com.bankingsystem.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.bankingsystem.card.entity.CardNetwork;
import com.bankingsystem.card.issuing.CardNumberGenerator;

class CardNumberGeneratorTest {

    @Test
    void generatedNumbersPassTheSameValidationTheApplicationApplies() {
        for (CardNetwork network : CardNetwork.values()) {
            String number = CardNumberGenerator.generateNumber(network);
            assertTrue(CardNumberGenerator.isValid(number), "invalid for " + network);
        }
    }

    @Test
    void generatedNumbersCanNeverBelongToARealCard() {
        for (CardNetwork network : CardNetwork.values()) {
            assertTrue(CardNumberGenerator.generateNumber(network).startsWith("09"),
                    "a demo number must start with the reserved industry identifier 0: " + network);
        }
    }

    @Test
    void amexHas15DigitsOthers16() {
        assertEquals(15, CardNumberGenerator.generateNumber(CardNetwork.AMEX).length());
        assertEquals(16, CardNumberGenerator.generateNumber(CardNetwork.VISA).length());
        assertEquals(16, CardNumberGenerator.generateNumber(CardNetwork.MEEZA).length());
    }

    @Test
    void numbersAreUnique() {
        assertNotEquals(CardNumberGenerator.generateNumber(CardNetwork.VISA),
                CardNumberGenerator.generateNumber(CardNetwork.VISA));
    }

    @Test
    void expiryIsAlwaysInTheFuture() {
        for (int i = 0; i < 200; i++) {
            assertTrue(CardNumberGenerator.generateExpiryDate().isAfter(java.time.LocalDate.now()));
        }
    }

    @Test
    void aNumberWithABrokenCheckDigitIsRejected() {
        String number = CardNumberGenerator.generateNumber(CardNetwork.VISA);
        int lastDigit = number.charAt(number.length() - 1) - '0';
        String broken = number.substring(0, number.length() - 1) + ((lastDigit + 1) % 10);
        assertFalse(CardNumberGenerator.isValid(broken));
    }
}
