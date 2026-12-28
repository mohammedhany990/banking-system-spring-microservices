package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A request the account it names cannot carry, such as a cheque book on a savings account. */
public class RequestAccountTypeException extends ApiFailure {

    public RequestAccountTypeException(String message) {
        super(HttpStatus.BAD_REQUEST, "SERVICE_REQUEST_ACCOUNT_TYPE_INVALID", message);
    }
}
