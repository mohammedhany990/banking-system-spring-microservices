package com.bankingsystem.card.issuing;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;

import com.bankingsystem.card.entity.Card;
import com.bankingsystem.card.entity.CardNetwork;
import com.bankingsystem.card.entity.CardStatus;
import com.bankingsystem.card.entity.CardType;
import com.bankingsystem.card.entity.LimitPeriod;

/**
 * Issues the card numbers this demo bank hands out.
 *
 * A generated number is deliberately not a number any bank could have issued: it starts
 * with a major industry identifier of 0, which ISO/IEC 7812 reserves and no issuer uses.
 * The check digit is still computed, so the number passes the same length and Luhn checks
 * the rest of the application applies, but it can never be mistaken for a real card.
 */
public final class CardNumberGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    /** Reserved industry identifier: no card in the world starts with 0. */
    private static final String DEMO_PREFIX = "09";

    private static final int STANDARD_LENGTH = 16;

    /** What a card can spend before its owner changes anything: 10,000 per payment, 40,000 a month. */
    public static final BigDecimal DEFAULT_PER_TRANSACTION_LIMIT = new BigDecimal("10000.00");
    public static final BigDecimal DEFAULT_PERIOD_LIMIT = new BigDecimal("40000.00");
    private static final int AMEX_LENGTH = 15;

    private CardNumberGenerator() {
    }

    public static Card issue(Long accountId, CardType type, CardNetwork network, String holderName) {
        return Card.builder()
                .cardNumber(generateNumber(network))
                .cardHolderName(holderName)
                .expiryDate(generateExpiryDate())
                .cardNetwork(network)
                .cardType(type)
                .status(CardStatus.ACTIVE)
                .accountId(accountId)
                .perTransactionLimit(DEFAULT_PER_TRANSACTION_LIMIT)
                .periodLimit(DEFAULT_PERIOD_LIMIT)
                .periodType(LimitPeriod.MONTHLY)
                .internationalEnabled(false)
                .pinAttempts(0)
                .build();
    }

    public static String generateNumber(CardNetwork network) {
        int length = lengthFor(network);
        StringBuilder digits = new StringBuilder(DEMO_PREFIX);
        while (digits.length() < length - 1) {
            digits.append(RANDOM.nextInt(10));
        }
        return digits.append(checkDigit(digits.toString())).toString();
    }

    public static boolean isValid(String number) {
        if (number == null || !number.matches("\\d+")) {
            return false;
        }
        if (number.length() != STANDARD_LENGTH && number.length() != AMEX_LENGTH) {
            return false;
        }
        return luhnSum(number) % 10 == 0;
    }

    public static String generateSecurityCode(CardNetwork network) {
        int digits = network == CardNetwork.AMEX ? 4 : 3;
        int minimum = (int) Math.pow(10, digits - 1);
        int maximum = (int) Math.pow(10, digits) - 1;
        return String.valueOf(RANDOM.nextInt(maximum - minimum + 1) + minimum);
    }

    /** An expiry between one and forty-eight months from today, on the last day of its month. */
    public static LocalDate generateExpiryDate() {
        LocalDate expiry = LocalDate.now().plusMonths(1 + RANDOM.nextInt(48));
        return expiry.withDayOfMonth(expiry.lengthOfMonth());
    }

    private static int lengthFor(CardNetwork network) {
        return network == CardNetwork.AMEX ? AMEX_LENGTH : STANDARD_LENGTH;
    }

    private static int checkDigit(String digits) {
        int sum = 0;
        boolean doubleIt = true;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int digit = digits.charAt(i) - '0';
            if (doubleIt) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleIt = !doubleIt;
        }
        return (10 - (sum % 10)) % 10;
    }

    private static int luhnSum(String number) {
        int sum = 0;
        boolean doubleIt = false;
        for (int i = number.length() - 1; i >= 0; i--) {
            int digit = number.charAt(i) - '0';
            if (doubleIt) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleIt = !doubleIt;
        }
        return sum;
    }
}
