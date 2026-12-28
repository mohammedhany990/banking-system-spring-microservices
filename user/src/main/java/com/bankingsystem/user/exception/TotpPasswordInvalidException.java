package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class TotpPasswordInvalidException extends ApiFailure {

    public TotpPasswordInvalidException() {
        super(HttpStatus.UNAUTHORIZED, "TOTP_PASSWORD_INVALID",
                "That password is not right.");
    }
}
