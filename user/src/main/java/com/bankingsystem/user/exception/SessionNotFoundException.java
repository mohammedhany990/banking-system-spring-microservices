package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class SessionNotFoundException extends ApiFailure {

    public SessionNotFoundException() {
        super(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "That session is not open on this account.");
    }
}
