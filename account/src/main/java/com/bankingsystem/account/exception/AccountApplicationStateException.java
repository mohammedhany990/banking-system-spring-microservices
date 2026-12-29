package com.bankingsystem.account.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class AccountApplicationStateException extends ApiFailure {
    public AccountApplicationStateException(String message) {
        super(HttpStatus.CONFLICT, "ACCOUNT_APPLICATION_STATE", message);
    }
}
