package com.bankingsystem.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.service.AccountNumberGenerator;

class AccountNumberGeneratorTest {

    private final AccountNumberGenerator generator = new AccountNumberGenerator();

    @Test
    void numbersAreSeventeenDigitsWithAValidLuhnCheckDigit() {
        for (int i = 0; i < 2_000; i++) {
            String number = generator.newAccountNumber(AccountType.CURRENT);
            assertTrue(number.matches("^20[0-9]{15}$"), number);
            assertTrue(luhnValid(number), "check digit should validate: " + number);
        }
    }

    @Test
    void theTypePrefixTellsTheTwoKindsApart() {
        assertTrue(generator.newAccountNumber(AccountType.SAVINGS).startsWith("10"));
        assertTrue(generator.newAccountNumber(AccountType.CURRENT).startsWith("20"));
    }

    @Test
    void theIbanIsTheEgyptianFormAndItsChecksumValidates() {
        String number = generator.newAccountNumber(AccountType.SAVINGS);
        String iban = generator.ibanFor(number);
        assertTrue(iban.matches("^EG[0-9]{27}$"), iban);
        assertTrue(iban.endsWith(number), iban);
        assertEquals(1, mod97(iban), "an IBAN validates when the rearranged value leaves remainder 1");
    }

    @Test
    void twentyThousandNumbersDoNotRepeatAndAreNotNeighbours() {
        Set<String> seen = new HashSet<>();
        String previous = null;
        int neighbours = 0;
        for (int i = 0; i < 20_000; i++) {
            String number = generator.newAccountNumber(AccountType.CURRENT);
            assertTrue(seen.add(number), "duplicate account number drawn: " + number);
            if (previous != null) {
                long gap = Math.abs(Long.parseLong(number.substring(2, 16)) - Long.parseLong(previous.substring(2, 16)));
                if (gap <= 1_000_000L) {
                    neighbours++;
                }
            }
            previous = number;
        }
        // A counted sequence would make every one of these a neighbour; a random draw almost never.
        assertTrue(neighbours < 10, "numbers look sequential: " + neighbours + " near neighbours in 20000 draws");
    }

    @Test
    void twoDrawsOfTheSameTypeDiffer() {
        assertNotEquals(generator.newAccountNumber(AccountType.CURRENT),
                generator.newAccountNumber(AccountType.CURRENT));
    }

    private static boolean luhnValid(String digits) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int index = digits.length() - 1; index >= 0; index--) {
            int digit = digits.charAt(index) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }

    private static int mod97(String iban) {
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        StringBuilder digits = new StringBuilder();
        for (char character : rearranged.toCharArray()) {
            if (Character.isDigit(character)) {
                digits.append(character);
            } else {
                digits.append(character - 'A' + 10);
            }
        }
        int remainder = 0;
        for (int index = 0; index < digits.length(); index++) {
            remainder = (remainder * 10 + (digits.charAt(index) - '0')) % 97;
        }
        return remainder;
    }
}
