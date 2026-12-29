package com.bankingsystem.account.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class AccountApplicationAlreadyOpenException extends ApiFailure {
    public AccountApplicationAlreadyOpenException(String message) {
        super(HttpStatus.CONFLICT, "ACCOUNT_APPLICATION_ALREADY_OPEN", message);
    }
}
