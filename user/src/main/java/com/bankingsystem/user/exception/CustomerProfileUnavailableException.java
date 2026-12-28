package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

/**
 * The customer service could not be reached to create the profile a new account needs. Nothing was
 * written: the registration rolls back with this, so the person can simply try again.
 */
public class CustomerProfileUnavailableException extends ApiFailure {

    public CustomerProfileUnavailableException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                "The customer profile could not be created right now; try again in a moment");
    }
}
