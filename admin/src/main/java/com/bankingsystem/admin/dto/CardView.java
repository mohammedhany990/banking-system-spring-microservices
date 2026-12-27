package com.bankingsystem.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CardView(Long id, String cardNumber, String cardHolderName, LocalDate expiryDate,
        String cardNetwork, String cardType, String status, Long accountId, BigDecimal spendingLimit) {
}
