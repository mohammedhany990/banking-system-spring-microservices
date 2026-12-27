package com.bankingsystem.contract;

import org.springframework.http.HttpStatus;

/**
 * Every failure a person can cause has its own subclass named for that failure, and the
 * subclass carries the status to answer with and the code the client keys off. Nothing else
 * in the codebase builds an error response by hand.
 */
public abstract class ApiFailure extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected ApiFailure(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    protected ApiFailure(HttpStatus status, String code, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
