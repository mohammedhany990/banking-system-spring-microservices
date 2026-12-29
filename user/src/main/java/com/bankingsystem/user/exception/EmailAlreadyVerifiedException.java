package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailAlreadyVerifiedException extends ApiFailure {

    public EmailAlreadyVerifiedException() {
        super(HttpStatus.CONFLICT, "EMAIL_ALREADY_VERIFIED",
                "This email address is already confirmed. Sign in instead.");
    }
}
