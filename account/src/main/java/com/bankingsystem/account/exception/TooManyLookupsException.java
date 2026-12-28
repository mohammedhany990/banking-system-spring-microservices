package com.bankingsystem.account.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** The caller asked what too many account numbers are in the last minute. */
public class TooManyLookupsException extends ApiFailure {
    public TooManyLookupsException() {
        super(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_LOOKUPS",
                "Too many account lookups in the last minute; wait a moment and try again");
    }
}
