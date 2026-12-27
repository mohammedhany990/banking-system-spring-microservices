package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class ForbiddenRequestException extends ApiFailure {

    public ForbiddenRequestException(String message) {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}
