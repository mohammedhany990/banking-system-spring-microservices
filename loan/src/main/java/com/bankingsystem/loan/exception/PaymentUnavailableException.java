package com.bankingsystem.loan.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class PaymentUnavailableException extends ApiFailure {
    public PaymentUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "TRANSACTION_UNAVAILABLE", message);
    }
}
