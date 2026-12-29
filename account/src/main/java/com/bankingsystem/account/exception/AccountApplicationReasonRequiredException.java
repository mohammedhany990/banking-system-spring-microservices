package com.bankingsystem.account.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class AccountApplicationReasonRequiredException extends ApiFailure {
    public AccountApplicationReasonRequiredException(String message) {
        super(HttpStatus.BAD_REQUEST, "ACCOUNT_APPLICATION_REASON_REQUIRED", message);
    }
}
