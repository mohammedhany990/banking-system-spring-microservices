package com.bankingsystem.bankaccount.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class BankAccountAlreadyExistsException extends ApiFailure {
    public BankAccountAlreadyExistsException(String message) {
        super(HttpStatus.CONFLICT, "ACCOUNT_ALREADY_EXISTS", message);
    }
}
