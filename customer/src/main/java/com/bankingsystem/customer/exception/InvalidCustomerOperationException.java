package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class InvalidCustomerOperationException extends ApiFailure {
    public InvalidCustomerOperationException(String message) {
        super(HttpStatus.BAD_REQUEST, "CUSTOMER_OPERATION_INVALID", message);
    }
}