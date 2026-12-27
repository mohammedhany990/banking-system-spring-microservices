package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class InvalidRefreshTokenException extends ApiFailure {

    public InvalidRefreshTokenException() {
        super(HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_INVALID", "This session is no longer valid. Sign in again.");
    }
}
