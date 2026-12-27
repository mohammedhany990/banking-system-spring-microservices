package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A call that needs a signed-in customer and arrived without one. */
public class NotAuthenticatedException extends ApiFailure {

    public NotAuthenticatedException(String message) {
        super(HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", message);
    }
}
