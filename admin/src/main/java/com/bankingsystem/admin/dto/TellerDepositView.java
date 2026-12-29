package com.bankingsystem.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TellerDepositView(String transactionId, Long accountId, String accountNumber, Long customerId,
        String customerName, BigDecimal amount, String source, String reference, String narration,
        String operator, String status, LocalDateTime postedAt, String entryNumber, BigDecimal balanceAfter,
        String reversalOf, String reversalReason, String message) {
}
