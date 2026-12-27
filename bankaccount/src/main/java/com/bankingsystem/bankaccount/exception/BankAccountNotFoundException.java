package com.bankingsystem.bankaccount.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class BankAccountNotFoundException extends ApiFailure {


    public BankAccountNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", message);
    }

    
}