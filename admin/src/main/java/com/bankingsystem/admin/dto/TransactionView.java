package com.bankingsystem.admin.dto;

import java.math.BigDecimal;

public record TransactionView(String transactionId, Long accountId, BigDecimal amount, String transactionType,
        String transactionStatus, String transactionDate, String referenceNumber) {
}
