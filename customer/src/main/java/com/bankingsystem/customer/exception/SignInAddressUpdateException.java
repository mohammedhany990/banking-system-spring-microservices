package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class SignInAddressUpdateException extends ApiFailure {

    public SignInAddressUpdateException(Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "SIGN_IN_ADDRESS_UNCHANGED",
                "The sign-in address could not be updated, so nothing was changed. Try again.", cause);
    }
}
