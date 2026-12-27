package com.bankingsystem.user.exception;

public class PasswordResetCodeException extends RuntimeException {

    public static final String MESSAGE = "That code is invalid or expired. Request a new one.";

    public PasswordResetCodeException() {
        super(MESSAGE);
    }
}
