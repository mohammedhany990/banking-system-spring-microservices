package com.bankingsystem.account.helper;

import java.util.ArrayList;
import java.util.List;

/**
 * What a payer is allowed to see of an account that is not their own: enough to recognise the
 * person they are paying, and nothing that would identify or reach them.
 */
public final class AccountMasks {

    private AccountMasks() {
    }

    /** "Mohammed Hany" becomes "M******* H***": the first letter of each word, then stars. */
    public static String name(String... words) {
        List<String> masked = new ArrayList<>();
        for (String word : words) {
            if (word == null || word.isBlank()) {
                continue;
            }
            String trimmed = word.trim();
            masked.add(Character.toUpperCase(trimmed.charAt(0)) + "*".repeat(Math.max(1, trimmed.length() - 1)));
        }
        return masked.isEmpty() ? null : String.join(" ", masked);
    }

    public static String lastFour(String accountNumber) {
        if (accountNumber == null) {
            return null;
        }
        String trimmed = accountNumber.trim();
        return trimmed.length() <= 4 ? trimmed : trimmed.substring(trimmed.length() - 4);
    }
}
