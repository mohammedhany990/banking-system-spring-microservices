package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One payment the customer has already set up that has not gone out yet, or one that was meant to
 * go out and did not: a dated transfer or a standing order. The kind and the state are stable words
 * so a screen can label them in the reader's language, and a payment that failed carries the code
 * that says why.
 */
public record UpcomingPayment(
        LocalDate dueOn,
        BigDecimal amount,
        String kind,
        String state,
        String description,
        String toAccountNumber,
        String failureReason) {
}
