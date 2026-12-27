package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class CurrentPasswordIncorrectException extends ApiFailure {

    public CurrentPasswordIncorrectException() {
        super(HttpStatus.BAD_REQUEST, "CURRENT_PASSWORD_INCORRECT", "The current password is not correct.");
    }
}
