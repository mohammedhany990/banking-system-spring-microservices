package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One payment the customer has already set up that has not gone out yet: a dated transfer or a
 * standing order. The kind is a stable word so a screen can label it in the reader's language.
 */
public record UpcomingPayment(
        LocalDate dueOn,
        BigDecimal amount,
        String kind,
        String description,
        String toAccountNumber) {
}
