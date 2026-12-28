package com.bankingsystem.notification.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

/**
 * The caller did not arrive with a token this service could tie to a customer. An inbox belongs to
 * someone, so a request that names nobody is refused as unauthorised, not as a bad request: there is
 * nothing wrong with what was sent, and a client that sees 400 cannot tell it should sign in again.
 */
public class NotAuthenticatedException extends ApiFailure {

    public NotAuthenticatedException() {
        super(HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", "Sign in to use this");
    }
}
