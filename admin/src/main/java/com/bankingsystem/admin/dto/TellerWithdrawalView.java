package com.bankingsystem.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TellerWithdrawalView(String transactionId, Long accountId, String accountNumber, Long customerId,
        BigDecimal amount, String reference, String narration, String operator, String status, LocalDateTime postedAt,
        String entryNumber, BigDecimal balanceAfter, String message) {
}
