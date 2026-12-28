package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class TotpPasswordRequiredException extends ApiFailure {

    public TotpPasswordRequiredException() {
        super(HttpStatus.BAD_REQUEST, "TOTP_PASSWORD_REQUIRED",
                "Confirm with your current password to change two-step sign-in.");
    }
}
