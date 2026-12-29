package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailVerificationCodeInvalidException extends ApiFailure {

    public EmailVerificationCodeInvalidException() {
        super(HttpStatus.BAD_REQUEST, "EMAIL_VERIFICATION_CODE_INVALID", "That code is not correct.");
    }
}
