package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class EmailVerificationResendTooSoonException extends ApiFailure {

    public EmailVerificationResendTooSoonException(String wait) {
        super(HttpStatus.TOO_MANY_REQUESTS, "EMAIL_VERIFICATION_RESEND_TOO_SOON",
                "A code was just sent. Ask for another one in " + wait + ".");
    }
}
