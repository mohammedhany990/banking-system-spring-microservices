package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailVerificationNotSentException extends ApiFailure {

    public EmailVerificationNotSentException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_VERIFICATION_NOT_SENT",
                "The code could not be sent. Try again.");
    }
}
