package com.bankingsystem.transaction.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class TransactionNotFoundException extends ApiFailure {
    public TransactionNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "TRANSACTION_NOT_FOUND", message);
    }
}