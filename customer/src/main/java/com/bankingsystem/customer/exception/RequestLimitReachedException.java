package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A customer already has as many requests of this kind open as the bank takes at once. */
public class RequestLimitReachedException extends ApiFailure {

    public RequestLimitReachedException(String message) {
        super(HttpStatus.CONFLICT, "SERVICE_REQUEST_LIMIT_REACHED", message);
    }
}
