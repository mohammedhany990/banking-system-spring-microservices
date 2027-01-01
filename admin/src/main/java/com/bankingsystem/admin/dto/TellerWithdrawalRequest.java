package com.bankingsystem.admin.dto;

import java.math.BigDecimal;

public record TellerWithdrawalRequest(Long accountId, BigDecimal amount, String reference, String narration) {
}
