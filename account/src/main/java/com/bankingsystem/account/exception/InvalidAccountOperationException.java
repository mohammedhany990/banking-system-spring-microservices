package com.bankingsystem.account.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class InvalidAccountOperationException extends ApiFailure {
    public InvalidAccountOperationException(String message) {
        super(HttpStatus.BAD_REQUEST, "ACCOUNT_OPERATION_INVALID", message);
    }
}
