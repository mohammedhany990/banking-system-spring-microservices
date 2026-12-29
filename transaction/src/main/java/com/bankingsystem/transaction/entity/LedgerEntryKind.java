package com.bankingsystem.transaction.entity;

public enum LedgerEntryKind {
    TELLER_DEPOSIT,
    TELLER_DEPOSIT_REVERSAL,
    WITHDRAWAL,
    TRANSFER,
    BILL_PAYMENT,
    LOAN_DISBURSEMENT,
    LOAN_REPAYMENT
}
