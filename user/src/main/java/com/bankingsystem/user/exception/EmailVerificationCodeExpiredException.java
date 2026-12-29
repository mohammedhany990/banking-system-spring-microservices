package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailVerificationCodeExpiredException extends ApiFailure {

    public EmailVerificationCodeExpiredException() {
        super(HttpStatus.BAD_REQUEST, "EMAIL_VERIFICATION_CODE_EXPIRED",
                "That code has expired. Ask for a new one.");
    }
}
