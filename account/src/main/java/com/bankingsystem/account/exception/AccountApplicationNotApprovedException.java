package com.bankingsystem.account.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class AccountApplicationNotApprovedException extends ApiFailure {
    public AccountApplicationNotApprovedException(String message) {
        super(HttpStatus.CONFLICT, "ACCOUNT_APPLICATION_NOT_APPROVED", message);
    }
}
