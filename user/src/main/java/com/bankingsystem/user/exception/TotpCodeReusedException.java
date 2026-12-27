package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class TotpCodeReusedException extends ApiFailure {

    public TotpCodeReusedException() {
        super(HttpStatus.UNAUTHORIZED, "TOTP_REUSED", "That authenticator code has already been used.");
    }
}
