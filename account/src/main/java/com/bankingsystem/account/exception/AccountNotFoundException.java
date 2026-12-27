package com.bankingsystem.account.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class AccountNotFoundException extends ApiFailure {


    public AccountNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", message);
    }

    
}