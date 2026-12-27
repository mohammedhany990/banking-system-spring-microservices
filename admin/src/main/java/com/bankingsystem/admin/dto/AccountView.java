package com.bankingsystem.admin.dto;

import java.math.BigDecimal;

public record AccountView(Long id, Long customerId, String accountNumber, String iban, BigDecimal balance,
        String accountType, boolean active, String openingStatus, String decisionReason) {
}
