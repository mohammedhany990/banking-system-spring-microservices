package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class CustomerAlreadyExistsException extends ApiFailure {
    public CustomerAlreadyExistsException(String message) {
        super(HttpStatus.CONFLICT, "CUSTOMER_ALREADY_EXISTS", message);
    }
}