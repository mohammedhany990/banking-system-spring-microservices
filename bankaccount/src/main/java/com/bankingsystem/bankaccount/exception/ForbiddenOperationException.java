package com.bankingsystem.bankaccount.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class ForbiddenOperationException extends ApiFailure {
    public ForbiddenOperationException(String message) {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}
