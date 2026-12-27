package com.bankingsystem.user.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class PasswordResetCodeException extends ApiFailure {

    public static final String MESSAGE = "That code is invalid or expired. Request a new one.";

    public PasswordResetCodeException() {
        super(HttpStatus.BAD_REQUEST, "PASSWORD_RESET_CODE_INVALID", MESSAGE);
    }
}
