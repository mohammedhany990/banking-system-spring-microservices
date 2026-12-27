package com.bankingsystem.card;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.bankingsystem.card.issuing.CardPin;

class CardPinTest {

    @Test
    void theStoredValueIsNotThePin() {
        String stored = CardPin.hash("4821");

        assertNotEquals("4821", stored);
        assertFalse(stored.contains("4821"));
    }

    @Test
    void theSamePinHashesDifferentlyEveryTime() {
        assertNotEquals(CardPin.hash("4821"), CardPin.hash("4821"));
    }

    @Test
    void theRightPinMatchesTheStoredHash() {
        String stored = CardPin.hash("4821");

        assertTrue(CardPin.matches("4821", stored));
    }

    @Test
    void theWrongPinDoesNotMatchTheStoredHash() {
        String stored = CardPin.hash("4821");

        assertFalse(CardPin.matches("4822", stored));
        assertFalse(CardPin.matches(null, stored));
    }

    @Test
    void aStoredValueThatIsNotOneOfOursNeverMatches() {
        assertFalse(CardPin.matches("4821", "4821"));
        assertFalse(CardPin.matches("4821", "bcrypt$whatever"));
        assertFalse(CardPin.matches("4821", null));
    }
}
