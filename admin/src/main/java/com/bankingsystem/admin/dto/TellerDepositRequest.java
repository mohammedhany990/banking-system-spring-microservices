package com.bankingsystem.admin.dto;

import java.math.BigDecimal;

public record TellerDepositRequest(Long accountId, BigDecimal amount, String source, String reference,
        String narration) {
}
