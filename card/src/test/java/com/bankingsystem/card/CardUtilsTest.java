package com.bankingsystem.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.bankingsystem.card.entity.CardNetwork;
import com.bankingsystem.card.helper.CardUtils;

class CardUtilsTest {

    @Test
    void generatedNumbersPassLuhn() {
        for (CardNetwork network : CardNetwork.values()) {
            String number = CardUtils.generateCardNumber(network);
            assertTrue(CardUtils.isValidCardNumber(number), "Luhn failed for " + network);
            assertEquals(network, CardUtils.detectNetwork(number));
        }
    }

    @Test
    void amexHas15DigitsOthers16() {
        assertEquals(15, CardUtils.generateCardNumber(CardNetwork.AMEX).length());
        assertEquals(16, CardUtils.generateCardNumber(CardNetwork.VISA).length());
        assertEquals(16, CardUtils.generateCardNumber(CardNetwork.MEEZA).length());
    }

    @Test
    void numbersAreUnique() {
        assertNotEquals(CardUtils.generateCardNumber(CardNetwork.VISA),
                CardUtils.generateCardNumber(CardNetwork.VISA));
    }
}
