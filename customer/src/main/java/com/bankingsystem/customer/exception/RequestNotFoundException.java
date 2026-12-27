package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class RequestNotFoundException extends ApiFailure {

    public RequestNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "SERVICE_REQUEST_NOT_FOUND", message);
    }
}
