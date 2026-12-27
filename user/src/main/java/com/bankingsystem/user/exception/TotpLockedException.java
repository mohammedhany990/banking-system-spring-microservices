package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class TotpLockedException extends ApiFailure {

    public TotpLockedException(String wait) {
        super(HttpStatus.TOO_MANY_REQUESTS, "TOTP_LOCKED",
                "Too many wrong authenticator codes. Two-step sign-in is paused for " + wait + ".");
    }
}
