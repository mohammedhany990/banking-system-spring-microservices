package com.bankingsystem.customer.service;

import java.time.LocalDate;
import java.util.Locale;

/**
 * The reference a customer quotes when they call about a request: two letters for the kind, the
 * year it was raised, and the row id padded so it reads the same wherever it is shown.
 */
public final class RequestReference {

    private RequestReference() {
    }

    public static String format(String prefix, Long id) {
        return prefix.toUpperCase(Locale.ROOT) + "-" + LocalDate.now().getYear() + "-"
                + String.format("%06d", id);
    }
}
