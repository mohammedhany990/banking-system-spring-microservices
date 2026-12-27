package com.bankingsystem.account.service;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

import com.bankingsystem.account.entity.AccountType;

/**
 * Builds the account number and the IBAN that goes with it.
 *
 * The account number is 17 digits, the length the Central Bank of Egypt gives the
 * BBAN: a two digit account type prefix, a fourteen digit number drawn at random, and a
 * Luhn check digit. The IBAN is the ISO 13616 Egyptian form, EG + two check digits +
 * a four digit bank code + a four digit branch code + the 17 digit account number.
 *
 * The fourteen digits are drawn rather than counted up. A number in a line tells anyone who
 * holds it how many accounts the bank has opened and what the numbers beside it are, so
 * walking the range would list the customers; a random number says nothing about its
 * neighbours.
 */
@Component
public class AccountNumberGenerator {

    private static final String COUNTRY_CODE = "EG";
    private static final String BANK_CODE = "0001";
    private static final String BRANCH_CODE = "0001";
    private static final String CURRENT_PREFIX = "20";
    private static final String SAVINGS_PREFIX = "10";
    private static final int RANDOM_DIGITS = 14;

    private final SecureRandom random = new SecureRandom();

    public String newAccountNumber(AccountType accountType) {
        String prefix = accountType == AccountType.CURRENT ? CURRENT_PREFIX : SAVINGS_PREFIX;
        StringBuilder digits = new StringBuilder(prefix.length() + RANDOM_DIGITS);
        digits.append(prefix);
        for (int index = 0; index < RANDOM_DIGITS; index++) {
            digits.append(random.nextInt(10));
        }
        String withoutCheckDigit = digits.toString();
        return withoutCheckDigit + luhnCheckDigit(withoutCheckDigit);
    }

    public String ibanFor(String accountNumber) {
        String basicAccountNumber = BANK_CODE + BRANCH_CODE + accountNumber;
        return COUNTRY_CODE + ibanCheckDigits(basicAccountNumber) + basicAccountNumber;
    }

    private static int luhnCheckDigit(String digits) {
        int sum = 0;
        boolean doubleDigit = true;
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
        return (10 - (sum % 10)) % 10;
    }

    private static String ibanCheckDigits(String basicAccountNumber) {
        String rearranged = basicAccountNumber + COUNTRY_CODE + "00";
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
        return String.format("%02d", 98 - remainder);
    }
}
