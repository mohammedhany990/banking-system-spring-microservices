package com.bankingsystem.user.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class TotpRequiredException extends ApiFailure {
    public TotpRequiredException() {
        super(HttpStatus.UNAUTHORIZED, "TOTP_REQUIRED", "TOTP code is required for this account");
    }
}
