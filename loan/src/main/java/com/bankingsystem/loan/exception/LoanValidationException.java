package com.bankingsystem.loan.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class LoanValidationException extends ApiFailure {
    public LoanValidationException(String message) {
        super(HttpStatus.BAD_REQUEST, "LOAN_INVALID", message);
    }
}