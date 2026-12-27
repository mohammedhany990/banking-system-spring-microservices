package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class CustomerNotFoundException extends ApiFailure {

    public CustomerNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", message);
    }   
}
