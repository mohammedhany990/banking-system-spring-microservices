package com.bankingsystem.account.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class AccountAlreadyExistsException extends ApiFailure {
    public AccountAlreadyExistsException(String message) {
        super(HttpStatus.CONFLICT, "ACCOUNT_ALREADY_EXISTS", message);
    }
}
