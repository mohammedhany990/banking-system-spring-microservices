package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailNotVerifiedException extends ApiFailure {

    public EmailNotVerifiedException() {
        super(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
                "This account has not confirmed its email address yet. Type the code we sent to finish signing up.");
    }
}
