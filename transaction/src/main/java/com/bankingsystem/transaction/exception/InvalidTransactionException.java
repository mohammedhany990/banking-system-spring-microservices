package com.bankingsystem.transaction.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class InvalidTransactionException extends ApiFailure {
    public InvalidTransactionException(String message) {
        super(HttpStatus.BAD_REQUEST, "TRANSACTION_INVALID", message);
    }
}