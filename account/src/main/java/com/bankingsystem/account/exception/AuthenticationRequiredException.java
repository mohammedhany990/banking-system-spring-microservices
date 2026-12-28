package com.bankingsystem.account.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** Looking an account number up is a signed-in action; there is nobody to show it to otherwise. */
public class AuthenticationRequiredException extends ApiFailure {
    public AuthenticationRequiredException(String message) {
        super(HttpStatus.UNAUTHORIZED, "AUTHENTICATION_REQUIRED", message);
    }
}
