package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailVerificationThrottledException extends ApiFailure {

    public EmailVerificationThrottledException(String wait) {
        super(HttpStatus.TOO_MANY_REQUESTS, "EMAIL_VERIFICATION_THROTTLED",
                "Too many confirmation attempts. Try again in " + wait + ".");
    }
}
