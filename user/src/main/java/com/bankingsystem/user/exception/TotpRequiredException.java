package com.bankingsystem.user.exception;

public class TotpRequiredException extends RuntimeException {
    public TotpRequiredException() {
        super("TOTP code is required for this account");
    }
}
