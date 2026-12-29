package com.bankingsystem.transaction.entity;

public enum TreasuryAccount {
    CASH_AT_BRANCH("CASH-AT-BRANCH"),
    CHEQUE_CLEARING("CHEQUE-CLEARING"),
    INCOMING_TRANSFER_CLEARING("INCOMING-TRANSFER-CLEARING"),
    LOANS_RECEIVABLE("LOANS-RECEIVABLE"),
    BILLERS_CLEARING("BILLERS-CLEARING");

    private final String code;

    TreasuryAccount(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static TreasuryAccount forDepositSource(DepositSource source) {
        return switch (source) {
            case CASH -> CASH_AT_BRANCH;
            case CHEQUE -> CHEQUE_CLEARING;
            case INCOMING_TRANSFER -> INCOMING_TRANSFER_CLEARING;
        };
    }
}
