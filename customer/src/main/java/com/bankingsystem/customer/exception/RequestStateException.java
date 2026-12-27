package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A request that has already been decided, or is otherwise past the point this action allows. */
public class RequestStateException extends ApiFailure {

    public RequestStateException(String message) {
        super(HttpStatus.CONFLICT, "SERVICE_REQUEST_STATE_INVALID", message);
    }
}
