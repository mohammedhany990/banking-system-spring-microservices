package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class BankWorkRequiredException extends ApiFailure {

    public BankWorkRequiredException() {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN", "This is the bank's own work, not something a caller can do");
    }
}
