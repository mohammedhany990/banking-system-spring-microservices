package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailVerificationAttemptsExceededException extends ApiFailure {

    public EmailVerificationAttemptsExceededException() {
        super(HttpStatus.TOO_MANY_REQUESTS, "EMAIL_VERIFICATION_ATTEMPTS_EXCEEDED",
                "Too many wrong codes. Ask for a new one.");
    }
}
