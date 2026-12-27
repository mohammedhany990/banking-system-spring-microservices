package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class PasswordConfirmationMismatchException extends ApiFailure {

    public PasswordConfirmationMismatchException() {
        super(HttpStatus.BAD_REQUEST, "PASSWORD_CONFIRMATION_MISMATCH",
                "The new password and its confirmation do not match.");
    }
}
