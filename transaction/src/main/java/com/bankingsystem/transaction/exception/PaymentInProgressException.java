package com.bankingsystem.transaction.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/**
 * A second copy of a payment that the bank is already taking. The request is well formed and the
 * caller should ask again for its result, so it is a conflict and not a bad request.
 */
public class PaymentInProgressException extends ApiFailure {
    public PaymentInProgressException(String message) {
        super(HttpStatus.CONFLICT, "PAYMENT_IN_PROGRESS", message);
    }
}
