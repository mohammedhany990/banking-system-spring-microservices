package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class InvalidTotpCodeException extends ApiFailure {

    public InvalidTotpCodeException() {
        super(HttpStatus.UNAUTHORIZED, "TOTP_INVALID", "That authenticator code is not right.");
    }
}
