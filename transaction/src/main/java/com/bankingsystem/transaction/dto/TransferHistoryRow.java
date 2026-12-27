package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One side of one transfer, as the customer sees it: which way it went, how much, to or from
 * which account, and where it stands. The counterparty number is null on transfers written
 * before it was recorded, and the screen says so rather than inventing one.
 */
public record TransferHistoryRow(
        Long transactionId,
        String referenceNumber,
        String direction,
        BigDecimal amount,
        String status,
        LocalDateTime transactionDate,
        String accountNumber,
        String counterpartyAccountNumber,
        String description) {
}
