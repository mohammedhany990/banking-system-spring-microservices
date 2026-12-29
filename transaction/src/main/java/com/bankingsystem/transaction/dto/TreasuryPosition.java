package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;

public record TreasuryPosition(String account, String code, BigDecimal debits, BigDecimal credits,
        BigDecimal balance) {
}
