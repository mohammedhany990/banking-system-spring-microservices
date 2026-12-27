package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailTakenException extends ApiFailure {

    public EmailTakenException(String email) {
        super(HttpStatus.CONFLICT, "EMAIL_TAKEN", "The address " + email + " is already registered");
    }
}
