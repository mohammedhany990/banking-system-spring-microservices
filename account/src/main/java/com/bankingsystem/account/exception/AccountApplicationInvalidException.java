package com.bankingsystem.account.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class AccountApplicationInvalidException extends ApiFailure {
    public AccountApplicationInvalidException(String message) {
        super(HttpStatus.BAD_REQUEST, "ACCOUNT_APPLICATION_INVALID", message);
    }
}
