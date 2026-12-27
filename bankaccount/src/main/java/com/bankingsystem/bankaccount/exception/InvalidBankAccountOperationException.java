package com.bankingsystem.bankaccount.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class InvalidBankAccountOperationException extends ApiFailure {
    public InvalidBankAccountOperationException(String message) {
        super(HttpStatus.BAD_REQUEST, "ACCOUNT_OPERATION_INVALID", message);
    }
}
