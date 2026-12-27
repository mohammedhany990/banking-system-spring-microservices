package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class RequestInvalidException extends ApiFailure {

    public RequestInvalidException(String message) {
        super(HttpStatus.BAD_REQUEST, "SERVICE_REQUEST_INVALID", message);
    }
}
