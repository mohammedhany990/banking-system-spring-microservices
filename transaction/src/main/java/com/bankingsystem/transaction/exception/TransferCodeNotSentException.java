package com.bankingsystem.transaction.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

/** The code could not be sent, so nothing was charged and the customer has to ask again. */
public class TransferCodeNotSentException extends ApiFailure {

    public TransferCodeNotSentException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, "TRANSFER_CODE_NOT_SENT",
                "The code could not be sent, so nothing was charged");
    }
}
