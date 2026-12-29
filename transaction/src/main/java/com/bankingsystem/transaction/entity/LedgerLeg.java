package com.bankingsystem.transaction.entity;

import java.math.BigDecimal;

public record LedgerLeg(LedgerAccountKind kind, TreasuryAccount treasury, Long bankAccountId, BigDecimal amount) {

    public static LedgerLeg treasury(TreasuryAccount account, BigDecimal amount) {
        return new LedgerLeg(LedgerAccountKind.TREASURY, account, null, amount);
    }

    public static LedgerLeg customer(Long bankAccountId, BigDecimal amount) {
        return new LedgerLeg(LedgerAccountKind.CUSTOMER, null, bankAccountId, amount);
    }
}
